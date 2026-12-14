package com.fourdspace.admin.service.system.dict;

import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.dict.DictItemRequest;
import com.fourdspace.admin.dto.system.dict.DictOptionVO;
import com.fourdspace.admin.dto.system.dict.DictTypeRequest;
import com.fourdspace.admin.entity.system.dict.SysDictItem;
import com.fourdspace.admin.entity.system.dict.SysDictType;
import com.fourdspace.admin.mapper.system.dict.SysDictItemMapper;
import com.fourdspace.admin.mapper.system.dict.SysDictTypeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 数据字典：管理端 CRUD + 业务读取工具。
 *
 * <p>读取结果按字典编码做进程内缓存（写操作提交后失效），因此不依赖 Redis；
 * 多实例部署时其他实例最多延迟一个缓存周期（10 分钟）看到变更。</p>
 */
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysDictService {
    public static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");
    private static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;
    private static final int MAX_OPTION_CODES = 20;

    private final SysDictTypeMapper typeMapper;
    private final SysDictItemMapper itemMapper;
    private final Map<String, CachedOptions> optionsCache = new ConcurrentHashMap<>();

    private record CachedOptions(List<DictOptionVO> options, long expiresAt) {}

    public IPage<SysDictType> page(long current, long size, String name, String code, Integer status) {
        if (current < 1 || size < 1 || size > 100 || (status != null && status != 0 && status != 1)) {
            throw new BusinessException("分页或状态参数不正确");
        }
        return typeMapper.selectPage(new Page<>(current, size), Wrappers.<SysDictType>lambdaQuery()
                .and(StrUtil.isNotBlank(name), q -> q
                        .like(SysDictType::getDictName, StrUtil.trim(name))
                        .or()
                        .like(SysDictType::getDictNameEn, StrUtil.trim(name)))
                .like(StrUtil.isNotBlank(code), SysDictType::getDictCode, StrUtil.trim(code))
                .eq(status != null, SysDictType::getStatus, status)
                .orderByAsc(SysDictType::getSortOrder).orderByAsc(SysDictType::getId));
    }

    public List<SysDictItem> items(long typeId) {
        requireType(typeId);
        return itemMapper.selectList(Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getDictId, typeId)
                .orderByAsc(SysDictItem::getSortOrder).orderByAsc(SysDictItem::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean createType(DictTypeRequest request) {
        SysDictType type = new SysDictType();
        type.setDictCode(request.dictCode());
        type.setDictName(request.dictName().trim());
        type.setDictNameEn(blankToNull(request.dictNameEn()));
        type.setStatus(request.status());
        type.setSortOrder(request.sortOrder());
        type.setRemark(StrUtil.trimToEmpty(request.remark()));
        try {
            boolean created = typeMapper.insert(type) == 1;
            evictAfterCommit(type.getDictCode());
            return created;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("字典编码已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean updateType(DictTypeRequest request) {
        if (request.id() == null) {
            throw new BusinessException("字典 ID 不能为空");
        }
        SysDictType existing = requireType(request.id());
        if (!Objects.equals(existing.getDictCode(), request.dictCode())) {
            throw new BusinessException("字典编码创建后不可修改");
        }
        checkChanged(typeMapper.update(null, Wrappers.<SysDictType>lambdaUpdate()
                .eq(SysDictType::getId, existing.getId())
                .set(SysDictType::getDictName, request.dictName().trim())
                .set(SysDictType::getDictNameEn, blankToNull(request.dictNameEn()))
                .set(SysDictType::getStatus, request.status())
                .set(SysDictType::getSortOrder, request.sortOrder())
                .set(SysDictType::getRemark, StrUtil.trimToEmpty(request.remark()))
                .set(SysDictType::getUpdateTime, LocalDateTime.now())));
        evictAfterCommit(existing.getDictCode());
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean removeType(long id) {
        SysDictType existing = requireType(id);
        itemMapper.delete(Wrappers.<SysDictItem>lambdaQuery().eq(SysDictItem::getDictId, id));
        checkChanged(typeMapper.deleteById(id));
        evictAfterCommit(existing.getDictCode());
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean createItem(long typeId, DictItemRequest request) {
        SysDictType type = requireType(typeId);
        SysDictItem item = fromRequest(request);
        item.setDictId(typeId);
        try {
            boolean created = itemMapper.insert(item) == 1;
            evictAfterCommit(type.getDictCode());
            return created;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("字典值已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean updateItem(long typeId, DictItemRequest request) {
        if (request.id() == null) {
            throw new BusinessException("字典项 ID 不能为空");
        }
        SysDictType type = requireType(typeId);
        requireItem(typeId, request.id());
        SysDictItem item = fromRequest(request);
        try {
            checkChanged(itemMapper.update(null, Wrappers.<SysDictItem>lambdaUpdate()
                    .eq(SysDictItem::getId, request.id())
                    .eq(SysDictItem::getDictId, typeId)
                    .set(SysDictItem::getItemLabel, item.getItemLabel())
                    .set(SysDictItem::getItemLabelEn, item.getItemLabelEn())
                    .set(SysDictItem::getItemValue, item.getItemValue())
                    .set(SysDictItem::getTagType, item.getTagType())
                    .set(SysDictItem::getStatus, item.getStatus())
                    .set(SysDictItem::getSortOrder, item.getSortOrder())
                    .set(SysDictItem::getUpdateTime, LocalDateTime.now())));
            evictAfterCommit(type.getDictCode());
            return true;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("字典值已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean removeItem(long typeId, long itemId) {
        SysDictType type = requireType(typeId);
        requireItem(typeId, itemId);
        checkChanged(itemMapper.deleteById(itemId));
        evictAfterCommit(type.getDictCode());
        return true;
    }

    /** 批量读取下拉数据，一次请求返回多个字典的启用项 */
    public Map<String, List<DictOptionVO>> options(String codes) {
        Map<String, List<DictOptionVO>> result = new LinkedHashMap<>();
        for (String code : parseCodes(codes)) {
            result.put(code, optionsOf(code));
        }
        return result;
    }

    /** 获取某个字典的启用项（按排序返回），字典不存在或已禁用时返回空列表 */
    public List<DictOptionVO> optionsOf(String code) {
        long now = System.currentTimeMillis();
        CachedOptions cached = optionsCache.get(code);
        if (cached != null && cached.expiresAt() > now) {
            return cached.options();
        }
        SysDictType type = typeMapper.selectOne(Wrappers.<SysDictType>lambdaQuery()
                .eq(SysDictType::getDictCode, code)
                .eq(SysDictType::getStatus, 1));
        if (type == null) {
            optionsCache.remove(code);
            return List.of();
        }
        List<DictOptionVO> options = itemMapper.selectList(Wrappers.<SysDictItem>lambdaQuery()
                        .eq(SysDictItem::getDictId, type.getId())
                        .eq(SysDictItem::getStatus, 1)
                        .orderByAsc(SysDictItem::getSortOrder).orderByAsc(SysDictItem::getId))
                .stream()
                .map(item -> new DictOptionVO(item.getItemLabel(), item.getItemLabelEn(),
                        item.getItemValue(), item.getTagType()))
                .toList();
        optionsCache.put(code, new CachedOptions(options, now + CACHE_TTL_MILLIS));
        return options;
    }

    /** 字典值对应的中文标签，找不到时返回 null */
    public String label(String code, String value) {
        if (value == null) {
            return null;
        }
        return optionsOf(code).stream()
                .filter(option -> value.equals(option.value()))
                .map(DictOptionVO::label)
                .findFirst()
                .orElse(null);
    }

    /** 字典值到中文标签的映射，可直接用于列表渲染 */
    public Map<String, String> labelMap(String code) {
        Map<String, String> labels = new LinkedHashMap<>();
        for (DictOptionVO option : optionsOf(code)) {
            labels.put(option.value(), option.label());
        }
        return labels;
    }

    public boolean contains(String code, String value) {
        return value != null && optionsOf(code).stream().anyMatch(option -> value.equals(option.value()));
    }

    private List<String> parseCodes(String codes) {
        if (StrUtil.isBlank(codes)) {
            throw new BusinessException("请指定字典编码");
        }
        LinkedHashSet<String> distinct = new LinkedHashSet<>();
        for (String raw : codes.split(",")) {
            String code = raw.trim();
            if (code.isEmpty()) {
                continue;
            }
            if (!CODE_PATTERN.matcher(code).matches()) {
                throw new BusinessException("字典编码格式不正确");
            }
            distinct.add(code);
            if (distinct.size() > MAX_OPTION_CODES) {
                throw new BusinessException("一次最多查询20个字典");
            }
        }
        if (distinct.isEmpty()) {
            throw new BusinessException("请指定字典编码");
        }
        return List.copyOf(distinct);
    }

    private SysDictType requireType(long id) {
        SysDictType type = typeMapper.selectById(id);
        if (type == null) {
            throw new BusinessException("字典不存在或已删除");
        }
        return type;
    }

    private SysDictItem requireItem(long typeId, long itemId) {
        SysDictItem item = itemMapper.selectById(itemId);
        if (item == null || !Objects.equals(item.getDictId(), typeId)) {
            throw new BusinessException("字典项不存在或已删除");
        }
        return item;
    }

    private SysDictItem fromRequest(DictItemRequest request) {
        SysDictItem item = new SysDictItem();
        item.setItemLabel(request.itemLabel().trim());
        item.setItemLabelEn(blankToNull(request.itemLabelEn()));
        item.setItemValue(request.itemValue());
        item.setTagType(blankToNull(request.tagType()));
        item.setStatus(request.status());
        item.setSortOrder(request.sortOrder());
        return item;
    }

    public void clearCache() {
        optionsCache.clear();
    }

    private void evictAfterCommit(String code) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    optionsCache.remove(code);
                }
            });
        } else {
            optionsCache.remove(code);
        }
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void checkChanged(int count) {
        if (count != 1) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
    }
}
