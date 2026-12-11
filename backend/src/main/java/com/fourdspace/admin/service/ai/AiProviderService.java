package com.fourdspace.admin.service.ai;

import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.config.AiProperties;
import com.fourdspace.admin.dto.ai.AvailableProviderVO;
import com.fourdspace.admin.dto.ai.ModelRequest;
import com.fourdspace.admin.dto.ai.ProviderRequest;
import com.fourdspace.admin.dto.ai.ProviderTestVO;
import com.fourdspace.admin.dto.ai.ProviderVO;
import com.fourdspace.admin.entity.ai.AiModel;
import com.fourdspace.admin.entity.ai.AiProvider;
import com.fourdspace.admin.mapper.ai.AiModelMapper;
import com.fourdspace.admin.mapper.ai.AiProviderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * AI 供应商与模型管理。
 *
 * <p>API Key 使用 AES-256-GCM 加密落库，接口只回显掩码；
 * 编辑时 apiKey 留空表示保持不变，clearApiKey=true 表示清除。</p>
 */
@Slf4j
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class AiProviderService {

    private static final int TEST_TIMEOUT_SECONDS = 20;

    private final AiProviderMapper providerMapper;
    private final AiModelMapper modelMapper;
    private final AiKeyCipher keyCipher;
    private final AiUpstreamClient upstreamClient;
    private final AiProperties properties;

    public IPage<ProviderVO> page(long current, long size, String providerName, String providerCode, Integer enabled) {
        if (current < 1 || size < 1 || size > 100 || (enabled != null && enabled != 0 && enabled != 1)) {
            throw new BusinessException("分页或状态参数不正确");
        }
        IPage<AiProvider> raw = providerMapper.selectPage(new Page<>(current, size),
                Wrappers.<AiProvider>lambdaQuery()
                        .like(StrUtil.isNotBlank(providerName), AiProvider::getProviderName, StrUtil.trim(providerName))
                        .like(StrUtil.isNotBlank(providerCode), AiProvider::getProviderCode, StrUtil.trim(providerCode))
                        .eq(enabled != null, AiProvider::getEnabled, enabled)
                        .orderByAsc(AiProvider::getSortOrder)
                        .orderByAsc(AiProvider::getId));
        List<Long> ids = raw.getRecords().stream().map(AiProvider::getId).toList();
        Map<Long, Long> modelCounts = ids.isEmpty() ? Map.of()
                : modelMapper.selectList(Wrappers.<AiModel>lambdaQuery()
                        .select(AiModel::getProviderId)
                        .in(AiModel::getProviderId, ids))
                .stream()
                .collect(Collectors.groupingBy(AiModel::getProviderId, Collectors.counting()));
        return raw.convert(provider -> toVO(provider, modelCounts.getOrDefault(provider.getId(), 0L)));
    }

    /** 对话页下拉数据：仅启用供应商与启用模型 */
    public List<AvailableProviderVO> available() {
        List<AiProvider> providers = providerMapper.selectList(Wrappers.<AiProvider>lambdaQuery()
                .eq(AiProvider::getEnabled, 1)
                .orderByAsc(AiProvider::getSortOrder)
                .orderByAsc(AiProvider::getId));
        if (providers.isEmpty()) return List.of();
        List<Long> ids = providers.stream().map(AiProvider::getId).toList();
        Map<Long, List<AiModel>> grouped = modelMapper.selectList(Wrappers.<AiModel>lambdaQuery()
                        .eq(AiModel::getEnabled, 1)
                        .in(AiModel::getProviderId, ids)
                        .orderByAsc(AiModel::getSortOrder)
                        .orderByAsc(AiModel::getId))
                .stream()
                .collect(Collectors.groupingBy(AiModel::getProviderId));
        List<AvailableProviderVO> result = new ArrayList<>();
        for (AiProvider provider : providers) {
            List<AiModel> models = grouped.get(provider.getId());
            if (models == null || models.isEmpty()) continue;
            result.add(new AvailableProviderVO(provider.getId(), provider.getProviderName(),
                    provider.getLogoUrl(),
                    models.stream()
                            .map(model -> new AvailableProviderVO.AvailableModelVO(
                                    model.getId(), model.getModelCode(), model.getDisplayName()))
                            .toList()));
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean create(ProviderRequest request) {
        AiProvider provider = new AiProvider();
        provider.setProviderCode(request.providerCode().trim());
        applyEditable(request, provider);
        String apiKey = StrUtil.trimToNull(request.apiKey());
        if (apiKey != null) {
            provider.setApiKeyCipher(keyCipher.encrypt(apiKey));
        }
        try {
            return providerMapper.insert(provider) == 1;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("供应商编码已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean update(ProviderRequest request) {
        if (request.id() == null) {
            throw new BusinessException("供应商 ID 不能为空");
        }
        AiProvider existing = requireProvider(request.id());
        if (!Objects.equals(existing.getProviderCode(), request.providerCode().trim())) {
            throw new BusinessException("供应商编码创建后不可修改");
        }
        var update = Wrappers.<AiProvider>lambdaUpdate()
                .eq(AiProvider::getId, existing.getId())
                .set(AiProvider::getProviderName, request.providerName().trim())
                .set(AiProvider::getLogoUrl, normalizeLogoUrl(request.logoUrl()))
                .set(AiProvider::getBaseUrl, normalizeBaseUrl(request.baseUrl()))
                .set(AiProvider::getEnabled, request.enabled())
                .set(AiProvider::getSortOrder, request.sortOrder())
                .set(AiProvider::getRemark, StrUtil.trimToEmpty(request.remark()));
        String apiKey = StrUtil.trimToNull(request.apiKey());
        if (apiKey != null) {
            update.set(AiProvider::getApiKeyCipher, keyCipher.encrypt(apiKey));
        } else if (Boolean.TRUE.equals(request.clearApiKey())) {
            update.set(AiProvider::getApiKeyCipher, null);
        }
        return providerMapper.update(null, update) > 0;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean remove(long id) {
        requireProvider(id);
        modelMapper.delete(Wrappers.<AiModel>lambdaQuery().eq(AiModel::getProviderId, id));
        return providerMapper.deleteById(id) > 0;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean createModel(long providerId, ModelRequest request) {
        requireProvider(providerId);
        AiModel model = new AiModel();
        model.setProviderId(providerId);
        applyModel(request, model);
        try {
            return modelMapper.insert(model) == 1;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("该供应商下模型编码已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean updateModel(long providerId, ModelRequest request) {
        if (request.id() == null) {
            throw new BusinessException("模型 ID 不能为空");
        }
        AiModel existing = requireModel(providerId, request.id());
        var update = Wrappers.<AiModel>lambdaUpdate()
                .eq(AiModel::getId, existing.getId())
                .eq(AiModel::getProviderId, providerId)
                .set(AiModel::getModelCode, request.modelCode().trim())
                .set(AiModel::getDisplayName, request.displayName().trim())
                .set(AiModel::getEnabled, request.enabled())
                .set(AiModel::getSortOrder, request.sortOrder());
        try {
            return modelMapper.update(null, update) > 0;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("该供应商下模型编码已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean removeModel(long providerId, long modelId) {
        requireModel(providerId, modelId);
        return modelMapper.deleteById(modelId) > 0;
    }

    public List<AiModel> models(long providerId) {
        requireProvider(providerId);
        return modelMapper.selectList(Wrappers.<AiModel>lambdaQuery()
                .eq(AiModel::getProviderId, providerId)
                .orderByAsc(AiModel::getSortOrder)
                .orderByAsc(AiModel::getId));
    }

    /** 用供应商下第一个启用模型发起一次最小对话，验证地址与 Key */
    public ProviderTestVO test(long id) {
        AiProvider provider = requireProvider(id);
        List<AiModel> models = modelMapper.selectList(Wrappers.<AiModel>lambdaQuery()
                .eq(AiModel::getProviderId, id)
                .eq(AiModel::getEnabled, 1)
                .orderByAsc(AiModel::getSortOrder)
                .orderByAsc(AiModel::getId)
                .last("LIMIT 1"));
        if (models.isEmpty()) {
            return new ProviderTestVO(false, 0, "请先在该供应商下添加并启用模型");
        }
        String apiKey = null;
        if (StrUtil.isNotBlank(provider.getApiKeyCipher())) {
            try {
                apiKey = keyCipher.decrypt(provider.getApiKeyCipher());
            } catch (BusinessException e) {
                return new ProviderTestVO(false, 0, e.getMessage());
            }
        }
        long started = System.currentTimeMillis();
        StringBuilder content = new StringBuilder();
        try {
            int timeout = Math.min(properties.getRequestTimeoutSeconds(), TEST_TIMEOUT_SECONDS);
            upstreamClient.stream(provider.getBaseUrl(), apiKey, models.get(0).getModelCode(),
                    List.of(new AiUpstreamClient.ChatTurn("user", "请仅回复：pong")),
                    timeout,
                    content::append,
                    () -> false,
                    body -> {
                    });
            long latency = System.currentTimeMillis() - started;
            if (content.isEmpty()) {
                return new ProviderTestVO(false, latency, "连接成功但模型未返回内容");
            }
            return new ProviderTestVO(true, latency, "连接成功");
        } catch (BusinessException e) {
            return new ProviderTestVO(false, System.currentTimeMillis() - started, e.getMessage());
        } catch (Exception e) {
            log.warn("AI 供应商连接测试失败, providerId={}", id, e);
            return new ProviderTestVO(false, System.currentTimeMillis() - started,
                    "连接失败：" + AiUpstreamClient.rootMessage(e));
        }
    }

    private void applyEditable(ProviderRequest request, AiProvider provider) {
        provider.setProviderName(request.providerName().trim());
        provider.setLogoUrl(normalizeLogoUrl(request.logoUrl()));
        provider.setBaseUrl(normalizeBaseUrl(request.baseUrl()));
        provider.setEnabled(request.enabled());
        provider.setSortOrder(request.sortOrder());
        provider.setRemark(StrUtil.trimToEmpty(request.remark()));
    }

    private static void applyModel(ModelRequest request, AiModel model) {
        model.setModelCode(request.modelCode().trim());
        model.setDisplayName(request.displayName().trim());
        model.setEnabled(request.enabled());
        model.setSortOrder(request.sortOrder());
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String value = baseUrl.trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    /** 留空表示不设置或清除；只接受 http(s):// 与站内 / 开头的地址 */
    private static String normalizeLogoUrl(String logoUrl) {
        String value = StrUtil.trimToNull(logoUrl);
        if (value == null) return null;
        if (!value.startsWith("http://") && !value.startsWith("https://") && !value.startsWith("/")) {
            throw new BusinessException("Logo 地址必须是 http(s):// 或 / 开头的地址");
        }
        return value;
    }

    private ProviderVO toVO(AiProvider provider, long modelCount) {
        String masked = null;
        boolean hasKey = StrUtil.isNotBlank(provider.getApiKeyCipher());
        if (hasKey) {
            try {
                masked = AiKeyCipher.mask(keyCipher.decrypt(provider.getApiKeyCipher()));
            } catch (BusinessException e) {
                masked = "******";
            }
        }
        return new ProviderVO(provider.getId(), provider.getProviderCode(), provider.getProviderName(),
                provider.getLogoUrl(),
                provider.getBaseUrl(), masked, hasKey, provider.getEnabled(), provider.getSortOrder(),
                provider.getRemark(), modelCount, provider.getCreateTime(), provider.getUpdateTime());
    }

    private AiProvider requireProvider(long id) {
        AiProvider provider = providerMapper.selectById(id);
        if (provider == null) throw new BusinessException("供应商不存在或已删除");
        return provider;
    }

    private AiModel requireModel(long providerId, long modelId) {
        AiModel model = modelMapper.selectById(modelId);
        if (model == null || !Objects.equals(model.getProviderId(), providerId)) {
            throw new BusinessException("模型不存在或不属于该供应商");
        }
        return model;
    }
}
