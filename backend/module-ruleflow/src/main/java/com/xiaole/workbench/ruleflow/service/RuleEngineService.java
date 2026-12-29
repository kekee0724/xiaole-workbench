package com.xiaole.workbench.ruleflow.service;

import com.xiaole.workbench.ruleflow.dto.RuleflowDtos;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.ActionSpec;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.DecisionSummary;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.EvaluateResult;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.RuleDto;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.RuleOutcome;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.RuleUpsertRequest;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.RuleVersionDto;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.VersionCreateRequest;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.VersionTargetRequest;
import com.xiaole.workbench.ruleflow.entity.RuleDefinition;
import com.xiaole.workbench.ruleflow.entity.RuleExecutionLog;
import com.xiaole.workbench.ruleflow.entity.RuleVersion;
import com.xiaole.workbench.ruleflow.repository.RuleDefinitionRepository;
import com.xiaole.workbench.ruleflow.repository.RuleExecutionLogRepository;
import com.xiaole.workbench.ruleflow.repository.RuleVersionRepository;
import com.xiaole.workbench.ruleflow.support.ConditionEvaluator;
import com.xiaole.workbench.ruleflow.support.JsonSupport;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 规则引擎：决策表 + AND/OR 条件表达式 + 四类动作（TAG/ROUTE/INTERCEPT/BONUS）。
 * 每次评估读取一次 ACTIVE 版本快照，保证同一次请求内版本钉住（热更新不影响在途请求）；
 * 每条规则逐条件落可解释日志（实际值/运算符/期望值/通过与否/最终动作）。
 */
@Service
public class RuleEngineService {

    private static final List<String> VALID_ACTIONS = List.of("TAG", "ROUTE", "INTERCEPT", "BONUS");
    private static final List<String> VALID_STRATEGIES = List.of("FIRST_MATCH", "ALL_MATCH");

    private final RuleDefinitionRepository definitionRepository;
    private final RuleVersionRepository versionRepository;
    private final RuleExecutionLogRepository logRepository;

    public RuleEngineService(
            RuleDefinitionRepository definitionRepository,
            RuleVersionRepository versionRepository,
            RuleExecutionLogRepository logRepository) {
        this.definitionRepository = definitionRepository;
        this.versionRepository = versionRepository;
        this.logRepository = logRepository;
    }

    public List<RuleDto> listRules() {
        return definitionRepository.findAllByOrderByCategoryAscCodeAsc().stream()
                .map(this::toDto)
                .toList();
    }

    public RuleDto getRule(String code) {
        return toDto(requireDefinition(code));
    }

    /** 创建规则及其 v1 版本；若 publish=true 则直接发布 v1。 */
    @Transactional
    public RuleDto createRule(RuleUpsertRequest req) {
        String code = requireText(req.code(), "rule code");
        if (definitionRepository.findByCode(code).isPresent()) {
            throw new IllegalArgumentException("规则 code 已存在: " + code);
        }
        String strategy = validateStrategy(req.conflictStrategy());
        String conditions = validateJsonObject(req.conditionsJson());
        String actions = validateActions(req.actionsJson());
        RuleDefinition def = new RuleDefinition();
        def.setCode(code);
        def.setName(requireText(req.name(), "rule name"));
        def.setCategory(req.category() == null || req.category().isBlank() ? "general" : req.category().trim());
        def.setDescription(req.description() == null ? "" : req.description().trim());
        def.setEnabled(req.enabled() == null || req.enabled());
        def.setConflictStrategy(strategy);
        def.setActiveVersion(Boolean.TRUE.equals(req.publish()) ? 1 : 0);
        def = definitionRepository.save(def);

        RuleVersion v1 = buildVersion(def.getId(), 1,
                Boolean.TRUE.equals(req.publish()) ? "ACTIVE" : "DRAFT",
                conditions, actions, req.priority() == null ? 100 : req.priority(),
                strategy, req.changeNote() == null ? "初始版本" : req.changeNote());
        versionRepository.save(v1);
        def.setActiveVersion(Boolean.TRUE.equals(req.publish()) ? 1 : 0);
        return toDto(definitionRepository.save(def));
    }

    /** 更新规则元信息；条件/动作需通过新版本接口改版，保证版本可追溯。 */
    @Transactional
    public RuleDto updateRule(String code, RuleUpsertRequest req) {
        RuleDefinition def = requireDefinition(code);
        if (req.name() != null && !req.name().isBlank()) def.setName(req.name().trim());
        if (req.category() != null && !req.category().isBlank()) def.setCategory(req.category().trim());
        if (req.description() != null) def.setDescription(req.description().trim());
        if (req.enabled() != null) def.setEnabled(req.enabled());
        if (req.conflictStrategy() != null) def.setConflictStrategy(validateStrategy(req.conflictStrategy()));
        return toDto(definitionRepository.save(def));
    }

    @Transactional
    public boolean deleteRule(String code) {
        RuleDefinition def = requireDefinition(code);
        versionRepository.findByDefinitionIdOrderByVersionNoDesc(def.getId())
                .forEach(versionRepository::delete);
        definitionRepository.delete(def);
        return true;
    }

    /** 改版生成新版本（按已有最大版本号 +1）；publish=true 时同步把旧版本归档并发布新版本。 */
    @Transactional
    public RuleVersionDto createVersion(String code, VersionCreateRequest req) {
        RuleDefinition def = requireDefinition(code);
        RuleVersion current = versionRepository.findByDefinitionIdAndStatus(def.getId(), "ACTIVE")
                .orElseGet(() -> versionRepository.findByDefinitionIdOrderByVersionNoDesc(def.getId())
                        .stream().findFirst().orElse(null));
        String conditions = validateJsonObject(req.conditionsJson());
        String actions = validateActions(req.actionsJson());
        int nextNo = current == null ? 1 : current.getVersionNo() + 1;
        String strategy = req.conflictStrategy() == null
                ? def.getConflictStrategy() : validateStrategy(req.conflictStrategy());
        boolean publish = Boolean.TRUE.equals(req.publish());
        if (publish) archiveActive(def.getId());
        RuleVersion version = buildVersion(def.getId(), nextNo, publish ? "ACTIVE" : "DRAFT",
                conditions, actions, req.priority() == null ? (current == null ? 100 : current.getPriority()) : req.priority(),
                strategy, req.changeNote() == null ? "" : req.changeNote());
        if (publish) version.setPublishedAt(LocalDateTime.now());
        version = versionRepository.save(version);
        if (publish) {
            def.setActiveVersion(nextNo);
            def.setConflictStrategy(strategy);
            definitionRepository.save(def);
        }
        return toVersionDto(version);
    }

    /** 发布指定版本（支持将 DRAFT/ARCHIVED 版本发布为 ACTIVE）。 */
    @Transactional
    public RuleVersionDto publish(String code, VersionTargetRequest req) {
        RuleDefinition def = requireDefinition(code);
        int target = req == null || req.versionNo() == null ? def.getActiveVersion() : req.versionNo();
        if (target <= 0) throw new IllegalArgumentException("没有可发布的版本，请先创建版本");
        RuleVersion version = versionRepository.findByDefinitionIdAndVersionNo(def.getId(), target)
                .orElseThrow(() -> new IllegalArgumentException("版本不存在: v" + target));
        archiveActive(def.getId());
        version.setStatus("ACTIVE");
        version.setPublishedAt(LocalDateTime.now());
        version = versionRepository.save(version);
        def.setActiveVersion(target);
        def.setConflictStrategy(version.getConflictStrategy());
        definitionRepository.save(def);
        return toVersionDto(version);
    }

    /** 回滚到历史版本：只变更 ACTIVE 指针并归档当前版本，历史版本与日志永久保留。 */
    @Transactional
    public RuleVersionDto rollback(String code, VersionTargetRequest req) {
        if (req == null || req.versionNo() == null) {
            throw new IllegalArgumentException("rollback 需要指定 versionNo");
        }
        return publish(code, req);
    }

    /**
     * 执行规则并落命中日志。
     * ruleCode 为空时执行全部启用且有 ACTIVE 版本的规则，按优先级与冲突策略汇总动作。
     */
    @Transactional
    public EvaluateResult evaluate(
            String ruleCode, String businessType, String businessId, Map<String, Object> fields) {
        Map<String, Object> input = fields == null ? Map.of() : fields;
        List<RuleVersion> activeVersions = new ArrayList<>();
        if (ruleCode != null && !ruleCode.isBlank()) {
            RuleDefinition def = requireDefinition(ruleCode.trim());
            if (!def.isEnabled()) throw new IllegalArgumentException("规则已停用: " + ruleCode);
            versionRepository.findByDefinitionIdAndStatus(def.getId(), "ACTIVE")
                    .ifPresent(activeVersions::add);
        } else {
            activeVersions.addAll(versionRepository.findByStatusOrderByPriorityAscIdAsc("ACTIVE"));
        }
        activeVersions.sort(Comparator.comparingInt(RuleVersion::getPriority)
                .thenComparingLong(RuleVersion::getId));
        // 一次请求内固定版本快照，热更新只影响后续请求
        Map<Long, RuleDefinition> defs = new HashMap<>();
        definitionRepository.findAll().forEach(d -> defs.put(d.getId(), d));
        String strategy = activeVersions.isEmpty() ? "FIRST_MATCH"
                : defs.getOrDefault(activeVersions.get(0).getDefinitionId(), new RuleDefinition())
                        .getConflictStrategy();

        List<RuleOutcome> outcomes = new ArrayList<>();
        List<ActionSpec> finalActions = new ArrayList<>();
        List<Long> logIds = new ArrayList<>();
        boolean firstMatched = false;
        boolean allMatch = "ALL_MATCH".equals(strategy);
        for (RuleVersion version : activeVersions) {
            RuleDefinition def = defs.get(version.getDefinitionId());
            if (def == null || !def.isEnabled()) continue;
            RuleOutcome outcome = executeOne(def, version, input, businessType, businessId, strategy);
            outcomes.add(outcome);
            logIds.add(saveLog(def, version, input, outcome, businessType, businessId));
            if (outcome.matched() && (allMatch || !firstMatched)) {
                finalActions.addAll(outcome.actions());
                firstMatched = true;
            }
        }
        DecisionSummary decision = summarize(finalActions);
        return new EvaluateResult(
                businessType == null ? "" : businessType,
                businessId == null ? "" : businessId,
                input, strategy, outcomes, finalActions, decision, logIds);
    }

    /** 供其他模块直接调用的单规则执行（返回完整决策摘要，仍逐条落日志）。 */
    public DecisionSummary evaluateForIntegration(
            String ruleCode, String businessType, String businessId, Map<String, Object> fields) {
        return evaluate(ruleCode, businessType, businessId, fields).decision();
    }

    private RuleOutcome executeOne(
            RuleDefinition def, RuleVersion version, Map<String, Object> input,
            String businessType, String businessId, String strategy) {
        ConditionEvaluator.Result result = ConditionEvaluator.evaluate(version.getConditionsJson(), input);
        List<ActionSpec> actions = parseActions(version.getActionsJson());
        String reason = result.passed()
                ? "命中规则「" + def.getName() + "」(" + strategy + ", priority="
                        + version.getPriority() + ", v" + version.getVersionNo() + ")：" + result.reason()
                : "未命中规则「" + def.getName() + "」(v" + version.getVersionNo() + ")：" + result.reason();
        List<RuleflowDtos.ConditionExplanation> explanations = result.explanations().stream()
                .map(e -> new RuleflowDtos.ConditionExplanation(
                        e.field(), e.operator(), e.expected(), e.actual(), e.passed(), e.note()))
                .toList();
        return new RuleOutcome(def.getCode(), def.getName(), version.getVersionNo(),
                result.passed(), strategy, reason, explanations, actions);
    }

    private Long saveLog(
            RuleDefinition def, RuleVersion version, Map<String, Object> input,
            RuleOutcome outcome, String businessType, String businessId) {
        RuleExecutionLog log = new RuleExecutionLog();
        log.setRuleCode(def.getCode());
        log.setVersionNo(version.getVersionNo());
        log.setRuleName(def.getName());
        log.setMatched(outcome.matched());
        log.setConflictStrategy(outcome.conflictStrategy());
        log.setInputJson(JsonSupport.write(input));
        log.setExplanationsJson(JsonSupport.write(outcome.explanations()));
        log.setActionsJson(JsonSupport.write(outcome.actions()));
        log.setReason(outcome.reason());
        log.setBusinessType(businessType == null ? "" : businessType);
        log.setBusinessId(businessId == null ? "" : businessId);
        return logRepository.save(log).getId();
    }

    private DecisionSummary summarize(List<ActionSpec> actions) {
        boolean intercepted = false;
        String interceptReason = "";
        List<String> tags = new ArrayList<>();
        Map<String, Object> routes = new LinkedHashMap<>();
        double bonus = 0;
        for (ActionSpec action : actions) {
            switch (action.type()) {
                case "INTERCEPT" -> {
                    intercepted = true;
                    if (interceptReason.isEmpty()) {
                        interceptReason = action.label() != null && !action.label().isBlank()
                                ? action.label() : "规则拦截";
                    }
                }
                case "TAG" -> tags.add(String.valueOf(action.value()));
                case "ROUTE" -> routes.put(action.key(), action.value());
                case "BONUS" -> {
                    try {
                        bonus += Double.parseDouble(String.valueOf(action.value()));
                    } catch (NumberFormatException ignored) {
                        // 非数值加分忽略，不影响其他动作
                    }
                }
                default -> { }
            }
        }
        return new DecisionSummary(intercepted, interceptReason, tags, routes, bonus);
    }

    public List<RuleflowDtos.LogDto> listLogs(String ruleCode, String businessType, String businessId, int limit) {
        int cap = Math.max(1, Math.min(200, limit));
        List<RuleExecutionLog> logs;
        if (ruleCode != null && !ruleCode.isBlank()) {
            logs = logRepository.findTop200ByRuleCodeOrderByIdDesc(ruleCode.trim());
        } else if (businessType != null && !businessType.isBlank()
                && businessId != null && !businessId.isBlank()) {
            logs = logRepository.findTop200ByBusinessTypeAndBusinessIdOrderByIdDesc(
                    businessType.trim(), businessId.trim());
        } else {
            logs = logRepository.findTop200ByOrderByIdDesc();
        }
        return logs.stream().limit(cap).map(this::toLogDto).toList();
    }

    private void archiveActive(Long definitionId) {
        versionRepository.findByDefinitionIdAndStatus(definitionId, "ACTIVE")
                .ifPresent(active -> {
                    active.setStatus("ARCHIVED");
                    versionRepository.save(active);
                });
    }

    private RuleVersion buildVersion(
            Long definitionId, int versionNo, String status, String conditions, String actions,
            int priority, String strategy, String note) {
        RuleVersion version = new RuleVersion();
        version.setDefinitionId(definitionId);
        version.setVersionNo(versionNo);
        version.setStatus(status);
        version.setConditionsJson(conditions);
        version.setActionsJson(actions);
        version.setPriority(priority);
        version.setConflictStrategy(strategy);
        version.setChangeNote(note == null ? "" : note);
        return version;
    }

    private RuleDefinition requireDefinition(String code) {
        return definitionRepository.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("规则不存在: " + code));
    }

    private static String requireText(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(label + " 不能为空");
        return value.trim();
    }

    private static String validateStrategy(String value) {
        String strategy = value == null || value.isBlank() ? "FIRST_MATCH" : value.trim().toUpperCase();
        if (!VALID_STRATEGIES.contains(strategy)) {
            throw new IllegalArgumentException("conflictStrategy 必须是 FIRST_MATCH / ALL_MATCH 之一");
        }
        return strategy;
    }

    private static String validateJsonObject(String json) {
        String value = json == null || json.isBlank() ? "{}" : json.trim();
        Object parsed = JsonSupport.tree(value);
        if (!(parsed instanceof com.fasterxml.jackson.databind.JsonNode node) || !node.isObject()) {
            throw new IllegalArgumentException("conditionsJson 必须是 JSON 对象");
        }
        ConditionEvaluator.evaluate(value, Map.of());
        return value;
    }

    private static String validateActions(String json) {
        String value = json == null || json.isBlank() ? "[]" : json.trim();
        List<ActionSpec> actions = parseActions(value);
        for (ActionSpec action : actions) {
            if (!VALID_ACTIONS.contains(action.type())) {
                throw new IllegalArgumentException("动作类型必须是 " + VALID_ACTIONS + " 之一");
            }
        }
        return JsonSupport.write(actions);
    }

    private static List<ActionSpec> parseActions(String json) {
        List<Map<String, Object>> rows = JsonSupport.list(json);
        List<ActionSpec> actions = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String type = String.valueOf(row.getOrDefault("type", "TAG")).toUpperCase();
            Object key = row.get("key");
            Object value = row.get("value");
            Object label = row.get("label");
            actions.add(new ActionSpec(type, key == null ? "" : String.valueOf(key), value,
                    label == null ? "" : String.valueOf(label)));
        }
        return actions;
    }

    private RuleDto toDto(RuleDefinition def) {
        List<RuleVersionDto> versions = versionRepository.findByDefinitionIdOrderByVersionNoDesc(def.getId())
                .stream().map(this::toVersionDto).toList();
        return new RuleDto(def.getId(), def.getCode(), def.getName(), def.getCategory(),
                def.getDescription(), def.isEnabled(), def.getConflictStrategy(),
                def.getActiveVersion(), versions, def.getCreatedAt(), def.getUpdatedAt());
    }

    private RuleVersionDto toVersionDto(RuleVersion v) {
        return new RuleVersionDto(v.getId(), v.getDefinitionId(), v.getVersionNo(), v.getStatus(),
                v.getConditionsJson(), v.getActionsJson(), v.getPriority(), v.getConflictStrategy(),
                v.getChangeNote(), v.getPublishedAt(), v.getCreatedAt());
    }

    private RuleflowDtos.LogDto toLogDto(RuleExecutionLog log) {
        return new RuleflowDtos.LogDto(log.getId(), log.getRuleCode(), log.getVersionNo(),
                log.getRuleName(), log.isMatched(), log.getConflictStrategy(),
                JsonSupport.map(log.getInputJson()),
                JsonSupport.read(log.getExplanationsJson(),
                        new com.fasterxml.jackson.core.type.TypeReference<List<RuleflowDtos.ConditionExplanation>>() {}),
                parseActions(log.getActionsJson()), log.getReason(), log.getBusinessType(),
                log.getBusinessId(), log.getCreatedAt());
    }
}
