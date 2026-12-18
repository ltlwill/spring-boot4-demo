package com.fourdspace.admin.service.system.dict;

import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.constant.ExcelConstants;
import com.fourdspace.admin.common.excel.ExcelSupport;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.dict.DictItemExcelRow;
import com.fourdspace.admin.dto.system.dict.DictItemRequest;
import com.fourdspace.admin.dto.system.dict.DictOptionVO;
import com.fourdspace.admin.dto.system.dict.DictTypeExcelRow;
import com.fourdspace.admin.dto.system.dict.DictTypeRequest;
import com.fourdspace.admin.dto.system.excel.ExcelImportResult;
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
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    private static final Pattern ITEM_VALUE_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,63}");
    private static final Set<String> TAG_TYPES = Set.of("default", "success", "warning", "error", "info");
    private static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;
    private static final int MAX_OPTION_CODES = 20;
    private static final int MAX_LABEL_LENGTH = 64;
    private static final int MAX_REMARK_LENGTH = 255;
    private static final String CODE_RULE_MESSAGE =
            "字典编码须以小写字母开头，只能包含小写字母、数字和下划线，最长64位";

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

    public byte[] exportDicts(String name, String code, Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw new BusinessException("状态参数不正确");
        }
        LambdaQueryWrapper<SysDictType> query = Wrappers.<SysDictType>lambdaQuery()
                .and(StrUtil.isNotBlank(name), q -> q
                        .like(SysDictType::getDictName, StrUtil.trim(name))
                        .or()
                        .like(SysDictType::getDictNameEn, StrUtil.trim(name)))
                .like(StrUtil.isNotBlank(code), SysDictType::getDictCode, StrUtil.trim(code))
                .eq(status != null, SysDictType::getStatus, status);
        Long typeCount = typeMapper.selectCount(query);
        if (typeCount != null && typeCount > ExcelSupport.MAX_EXPORT_ROWS) {
            throw new BusinessException("导出数据超过 " + ExcelSupport.MAX_EXPORT_ROWS + " 行，请缩小筛选范围后重试");
        }
        query.orderByAsc(SysDictType::getSortOrder).orderByAsc(SysDictType::getId);
        List<SysDictType> types = typeMapper.selectList(query);
        List<Long> typeIds = types.stream().map(SysDictType::getId).toList();
        List<SysDictItem> items = typeIds.isEmpty() ? List.of()
                : itemMapper.selectList(Wrappers.<SysDictItem>lambdaQuery()
                        .in(SysDictItem::getDictId, typeIds)
                        .orderByAsc(SysDictItem::getDictId)
                        .orderByAsc(SysDictItem::getSortOrder)
                        .orderByAsc(SysDictItem::getId));
        if ((long) types.size() + items.size() > ExcelSupport.MAX_EXPORT_ROWS) {
            throw new BusinessException("导出数据超过 " + ExcelSupport.MAX_EXPORT_ROWS + " 行，请缩小筛选范围后重试");
        }
        Map<Long, String> codeById = new HashMap<>();
        for (SysDictType type : types) {
            codeById.put(type.getId(), type.getDictCode());
        }
        List<DictTypeExcelRow> typeRows = types.stream().map(this::toDictTypeExportRow).toList();
        List<DictItemExcelRow> itemRows = items.stream().map(item -> new DictItemExcelRow(
                ExcelSupport.escapeFormula(codeById.get(item.getDictId())),
                ExcelSupport.escapeFormula(item.getItemValue()),
                ExcelSupport.escapeFormula(item.getItemLabel()),
                ExcelSupport.escapeFormula(StrUtil.nullToEmpty(item.getItemLabelEn())),
                ExcelSupport.escapeFormula(StrUtil.nullToEmpty(item.getTagType())),
                item.getStatus() != null && item.getStatus() == 1
                        ? ExcelConstants.TEXT_ENABLED : ExcelConstants.TEXT_DISABLED,
                item.getSortOrder() == null ? "0" : String.valueOf(item.getSortOrder()))).toList();
        return writeDictWorkbook(typeRows, itemRows);
    }

    public byte[] dictImportTemplate() {
        return writeDictWorkbook(List.of(), List.of());
    }

    @Transactional(rollbackFor = Exception.class)
    public ExcelImportResult importDicts(MultipartFile file) {
        byte[] content = ExcelSupport.readImportBytes(file);
        List<String> sheetNames = ExcelSupport.sheetNames(content);
        for (String required : List.of(ExcelConstants.SHEET_DICT_TYPE, ExcelConstants.SHEET_DICT_ITEM)) {
            if (!sheetNames.contains(required)) {
                throw new BusinessException("导入文件缺少工作表「" + required + "」");
            }
        }
        List<ExcelSupport.SheetRow<DictTypeExcelRow>> typeRows = ExcelSupport.readSheetByName(
                content, DictTypeExcelRow.class, ExcelConstants.SHEET_DICT_TYPE, ExcelSupport.MAX_IMPORT_ROWS);
        int remaining = Math.max(0, ExcelSupport.MAX_IMPORT_ROWS - typeRows.size());
        List<ExcelSupport.SheetRow<DictItemExcelRow>> itemRows = ExcelSupport.readSheetByName(
                content, DictItemExcelRow.class, ExcelConstants.SHEET_DICT_ITEM, remaining);
        int total = typeRows.size() + itemRows.size();
        if (total == 0) {
            throw new BusinessException("导入文件没有可导入的数据");
        }

        Map<String, SysDictType> typesByCode = new HashMap<>();
        for (SysDictType type : typeMapper.selectList(null)) {
            if (type.getDictCode() != null) {
                typesByCode.put(type.getDictCode(), type);
            }
        }
        Map<Long, Map<String, SysDictItem>> itemsByType = new HashMap<>();
        for (SysDictItem item : itemMapper.selectList(null)) {
            itemsByType.computeIfAbsent(item.getDictId(), key -> new HashMap<>()).put(item.getItemValue(), item);
        }

        List<ExcelImportResult.RowError> errors = new ArrayList<>();
        Set<String> seenTypeCodes = new HashSet<>();
        Set<String> plannedTypeCodes = new HashSet<>();
        List<DictTypePlan> typePlans = new ArrayList<>();
        for (ExcelSupport.SheetRow<DictTypeExcelRow> sheetRow : typeRows) {
            DictTypeExcelRow row = sheetRow.data();
            List<String> rowErrors = new ArrayList<>();
            String dictCode = StrUtil.trim(row.getDictCode());
            SysDictType existing = null;
            if (StrUtil.isBlank(dictCode)) {
                rowErrors.add("字典编码不能为空");
            } else if (!CODE_PATTERN.matcher(dictCode).matches()) {
                rowErrors.add(CODE_RULE_MESSAGE);
            } else {
                if (!seenTypeCodes.add(dictCode)) {
                    rowErrors.add("字典编码在文件中重复：" + dictCode);
                }
                plannedTypeCodes.add(dictCode);
                existing = typesByCode.get(dictCode);
            }
            String dictName = StrUtil.trim(row.getDictName());
            if (StrUtil.isBlank(dictName)) {
                rowErrors.add("字典名称不能为空");
            } else if (dictName.length() > MAX_LABEL_LENGTH) {
                rowErrors.add("字典名称不能超过" + MAX_LABEL_LENGTH + "个字符");
            }
            String dictNameEn = StrUtil.trimToNull(row.getDictNameEn());
            if (dictNameEn != null && dictNameEn.length() > MAX_LABEL_LENGTH) {
                rowErrors.add("英文名称不能超过" + MAX_LABEL_LENGTH + "个字符");
            }
            String remark = StrUtil.trimToEmpty(row.getRemark());
            if (remark.length() > MAX_REMARK_LENGTH) {
                rowErrors.add("备注不能超过" + MAX_REMARK_LENGTH + "个字符");
            }
            Integer status = ExcelSupport.parseStatus(row.getStatus(), rowErrors);
            Integer sortOrder = ExcelSupport.parseSortOrder(row.getSortOrder(), rowErrors);
            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportResult.RowError(sheetRow.rowNumber(),
                        "[" + ExcelConstants.SHEET_DICT_TYPE + "] " + String.join("；", rowErrors)));
                continue;
            }
            typePlans.add(new DictTypePlan(existing, dictCode, dictName, dictNameEn, status, sortOrder, remark));
        }

        Set<String> seenItems = new HashSet<>();
        List<DictItemPlan> itemPlans = new ArrayList<>();
        for (ExcelSupport.SheetRow<DictItemExcelRow> sheetRow : itemRows) {
            DictItemExcelRow row = sheetRow.data();
            List<String> rowErrors = new ArrayList<>();
            String dictCode = StrUtil.trim(row.getDictCode());
            boolean codeResolvable = false;
            if (StrUtil.isBlank(dictCode)) {
                rowErrors.add("字典编码不能为空");
            } else if (!CODE_PATTERN.matcher(dictCode).matches()) {
                rowErrors.add("字典编码格式不正确");
            } else if (!typesByCode.containsKey(dictCode) && !plannedTypeCodes.contains(dictCode)) {
                rowErrors.add("字典编码不存在：" + dictCode);
            } else {
                codeResolvable = true;
            }
            String itemValue = StrUtil.trim(row.getItemValue());
            boolean valueValid = false;
            if (StrUtil.isBlank(itemValue)) {
                rowErrors.add("字典值不能为空");
            } else if (!ITEM_VALUE_PATTERN.matcher(itemValue).matches()) {
                rowErrors.add("字典值只能包含字母、数字、下划线、点和短横线，最长64位");
            } else {
                valueValid = true;
            }
            if (codeResolvable && valueValid && !seenItems.add(dictCode + "\u0000" + itemValue)) {
                rowErrors.add("字典项在文件中重复：" + dictCode + "/" + itemValue);
            }
            String itemLabel = StrUtil.trim(row.getItemLabel());
            if (StrUtil.isBlank(itemLabel)) {
                rowErrors.add("字典标签不能为空");
            } else if (itemLabel.length() > MAX_LABEL_LENGTH) {
                rowErrors.add("字典标签不能超过" + MAX_LABEL_LENGTH + "个字符");
            }
            String itemLabelEn = StrUtil.trimToNull(row.getItemLabelEn());
            if (itemLabelEn != null && itemLabelEn.length() > MAX_LABEL_LENGTH) {
                rowErrors.add("英文标签不能超过" + MAX_LABEL_LENGTH + "个字符");
            }
            String tagType = StrUtil.trimToNull(row.getTagType());
            if (tagType != null && !TAG_TYPES.contains(tagType)) {
                rowErrors.add("标签样式不正确（可选：default、success、warning、error、info）");
            }
            Integer status = ExcelSupport.parseStatus(row.getStatus(), rowErrors);
            Integer sortOrder = ExcelSupport.parseSortOrder(row.getSortOrder(), rowErrors);

            SysDictItem existingItem = null;
            if (codeResolvable && valueValid) {
                SysDictType existingType = typesByCode.get(dictCode);
                if (existingType != null) {
                    Map<String, SysDictItem> typeItems = itemsByType.get(existingType.getId());
                    existingItem = typeItems == null ? null : typeItems.get(itemValue);
                }
            }
            if (!rowErrors.isEmpty()) {
                errors.add(new ExcelImportResult.RowError(sheetRow.rowNumber(),
                        "[" + ExcelConstants.SHEET_DICT_ITEM + "] " + String.join("；", rowErrors)));
                continue;
            }
            itemPlans.add(new DictItemPlan(existingItem, dictCode, itemValue, itemLabel, itemLabelEn,
                    tagType, status, sortOrder));
        }

        if (!errors.isEmpty()) {
            return ExcelImportResult.failed(total, errors);
        }

        Map<String, Long> codeToId = new HashMap<>();
        for (Map.Entry<String, SysDictType> entry : typesByCode.entrySet()) {
            codeToId.put(entry.getKey(), entry.getValue().getId());
        }
        Set<String> touchedCodes = new LinkedHashSet<>();
        for (DictTypePlan plan : typePlans) {
            if (plan.existing() == null) {
                SysDictType type = new SysDictType();
                type.setDictCode(plan.dictCode());
                type.setDictName(plan.dictName());
                type.setDictNameEn(plan.dictNameEn());
                type.setStatus(plan.status());
                type.setSortOrder(plan.sortOrder());
                type.setRemark(plan.remark());
                try {
                    if (typeMapper.insert(type) != 1) {
                        throw new BusinessException("导入字典失败，请稍后重试");
                    }
                } catch (DuplicateKeyException e) {
                    throw new BusinessException("字典编码已存在");
                }
                codeToId.put(plan.dictCode(), type.getId());
            } else {
                try {
                    checkChanged(typeMapper.update(null, Wrappers.<SysDictType>lambdaUpdate()
                            .eq(SysDictType::getId, plan.existing().getId())
                            .set(SysDictType::getDictName, plan.dictName())
                            .set(SysDictType::getDictNameEn, plan.dictNameEn())
                            .set(SysDictType::getStatus, plan.status())
                            .set(SysDictType::getSortOrder, plan.sortOrder())
                            .set(SysDictType::getRemark, plan.remark())
                            .set(SysDictType::getUpdateTime, LocalDateTime.now())));
                } catch (DuplicateKeyException e) {
                    throw new BusinessException("字典编码已存在");
                }
            }
            touchedCodes.add(plan.dictCode());
        }
        for (DictItemPlan plan : itemPlans) {
            Long dictId = codeToId.get(plan.dictCode());
            if (dictId == null) {
                throw new BusinessException("字典编码不存在：" + plan.dictCode());
            }
            if (plan.existing() == null) {
                SysDictItem item = new SysDictItem();
                item.setDictId(dictId);
                item.setItemValue(plan.itemValue());
                item.setItemLabel(plan.itemLabel());
                item.setItemLabelEn(plan.itemLabelEn());
                item.setTagType(plan.tagType());
                item.setStatus(plan.status());
                item.setSortOrder(plan.sortOrder());
                try {
                    if (itemMapper.insert(item) != 1) {
                        throw new BusinessException("导入字典项失败，请稍后重试");
                    }
                } catch (DuplicateKeyException e) {
                    throw new BusinessException("字典值已存在");
                }
            } else {
                try {
                    checkChanged(itemMapper.update(null, Wrappers.<SysDictItem>lambdaUpdate()
                            .eq(SysDictItem::getId, plan.existing().getId())
                            .eq(SysDictItem::getDictId, dictId)
                            .set(SysDictItem::getItemValue, plan.itemValue())
                            .set(SysDictItem::getItemLabel, plan.itemLabel())
                            .set(SysDictItem::getItemLabelEn, plan.itemLabelEn())
                            .set(SysDictItem::getTagType, plan.tagType())
                            .set(SysDictItem::getStatus, plan.status())
                            .set(SysDictItem::getSortOrder, plan.sortOrder())
                            .set(SysDictItem::getUpdateTime, LocalDateTime.now())));
                } catch (DuplicateKeyException e) {
                    throw new BusinessException("字典值已存在");
                }
            }
            touchedCodes.add(plan.dictCode());
        }
        for (String code : touchedCodes) {
            evictAfterCommit(code);
        }
        return ExcelImportResult.success(total);
    }

    private byte[] writeDictWorkbook(List<DictTypeExcelRow> typeRows, List<DictItemExcelRow> itemRows) {
        return ExcelSupport.writeSheets(List.of(
                new ExcelSupport.SheetData(ExcelConstants.SHEET_DICT_TYPE, DictTypeExcelRow.class, typeRows),
                new ExcelSupport.SheetData(ExcelConstants.SHEET_DICT_ITEM, DictItemExcelRow.class, itemRows)));
    }

    private DictTypeExcelRow toDictTypeExportRow(SysDictType type) {
        return new DictTypeExcelRow(
                ExcelSupport.escapeFormula(type.getDictCode()),
                ExcelSupport.escapeFormula(type.getDictName()),
                ExcelSupport.escapeFormula(StrUtil.nullToEmpty(type.getDictNameEn())),
                type.getStatus() != null && type.getStatus() == 1
                        ? ExcelConstants.TEXT_ENABLED : ExcelConstants.TEXT_DISABLED,
                type.getSortOrder() == null ? "0" : String.valueOf(type.getSortOrder()),
                ExcelSupport.escapeFormula(StrUtil.nullToEmpty(type.getRemark())));
    }

    private record DictTypePlan(SysDictType existing, String dictCode, String dictName, String dictNameEn,
                                Integer status, Integer sortOrder, String remark) {
    }

    private record DictItemPlan(SysDictItem existing, String dictCode, String itemValue, String itemLabel,
                                String itemLabelEn, String tagType, Integer status, Integer sortOrder) {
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
