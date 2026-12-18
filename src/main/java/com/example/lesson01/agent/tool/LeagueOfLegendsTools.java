package com.example.lesson01.agent.tool;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class LeagueOfLegendsTools {
    private static final List<String> SUPPORTED_POSITIONS = List.of("上路", "打野", "中路", "下路", "辅助");
    private static final List<String> SUPPORTED_PHASES = List.of("前期", "中期", "后期");
    private static final List<String> SUPPORTED_TERMS = List.of(
            "补刀", "对线", "Gank", "游走", "视野", "控线", "推线", "开团", "拉扯", "Carry"
    );

    @Tool(
            name = "get_league_of_legends_overview",
            description = "介绍英雄联盟的游戏类型、基本地图、获胜条件和核心玩法。"
                    + "当用户询问英雄联盟是什么、怎么玩、如何获胜或需要新手入门介绍时使用。"
    )
    public GameOverview getGameOverview() {
        return new GameOverview(
                "5 对 5 多人在线战术竞技游戏（MOBA）",
                "召唤师峡谷",
                "摧毁敌方基地中的水晶枢纽",
                List.of(
                        "选择英雄并与队友分配五个位置",
                        "通过补刀、击败英雄和争夺资源获得金币与经验",
                        "摧毁防御塔，逐步扩大地图控制范围",
                        "围绕小龙、峡谷先锋和纳什男爵等中立资源组织团队行动",
                        "赢下关键团战并推进至敌方基地"
                ),
                List.of("先熟悉一个位置", "练习补刀和观察小地图", "优先配合团队目标", "避免只关注击杀数")
        );
    }

    @Tool(
            name = "get_lol_position_guide",
            description = "查询英雄联盟指定分路或位置的活动区域、主要职责和新手建议。"
                    + "支持上路、打野、中路、下路和辅助，也支持 top、jungle、mid、adc、support。"
    )
    public PositionGuide getPositionGuide(
            @ToolParam(description = "要了解的位置，例如：上路、打野、中路、下路、辅助") String position
    ) {
        String normalized = normalizePosition(position);
        return switch (normalized) {
            case "上路" -> new PositionGuide(
                    normalized,
                    "地图上方的单人兵线",
                    List.of("稳定发育和管理兵线", "承受边线压力", "在合适时机传送或参团"),
                    List.of("战士", "坦克"),
                    List.of("先学会控制换血距离", "关注敌方打野位置", "不要为一次补刀承受过多伤害")
            );
            case "打野" -> new PositionGuide(
                    normalized,
                    "三条兵线之间的野区",
                    List.of("规划野怪路线", "支援兵线并制造人数优势", "组织小龙、先锋和男爵争夺"),
                    List.of("战士", "刺客", "坦克"),
                    List.of("开局前确定清野路线", "支援前观察兵线状态", "用信号沟通资源决策")
            );
            case "中路" -> new PositionGuide(
                    normalized,
                    "地图中央的单人兵线",
                    List.of("快速清线并保持中路控制", "支援上下河道", "在团战中提供爆发或持续输出"),
                    List.of("法师", "刺客"),
                    List.of("清线后再游走", "同时观察两侧河道", "根据英雄射程选择换血方式")
            );
            case "下路" -> new PositionGuide(
                    normalized,
                    "地图下方的双人兵线，通常由射手承担输出位",
                    List.of("稳定获取金币", "在安全位置持续输出", "配合辅助控制下半区资源"),
                    List.of("射手"),
                    List.of("优先保证补刀", "保持与辅助的行动节奏一致", "团战中先攻击安全范围内的目标")
            );
            case "辅助" -> new PositionGuide(
                    normalized,
                    "前期通常与下路同行，之后围绕队友和地图目标活动",
                    List.of("保护队友或寻找开团机会", "布置并清除视野", "协助队伍控制地图和资源"),
                    List.of("坦克", "软辅", "法师"),
                    List.of("不要长时间抢占队友经济", "回城后补充控制守卫", "游走前确认下路队友处于安全状态")
            );
            default -> throw new IllegalArgumentException("不支持的位置：" + position + "，可选值：" + SUPPORTED_POSITIONS);
        };
    }

    @Tool(
            name = "get_lol_match_phase_guide",
            description = "介绍英雄联盟前期、中期或后期的主要目标、行动重点和常见错误。"
                    + "当用户询问某个对局阶段应该做什么时使用。"
    )
    public MatchPhaseGuide getMatchPhaseGuide(
            @ToolParam(description = "要了解的对局阶段：前期、中期或后期") String phase
    ) {
        String normalized = normalizePhase(phase);
        return switch (normalized) {
            case "前期" -> new MatchPhaseGuide(
                    normalized,
                    List.of("获取稳定的金币与经验", "建立兵线和视野优势", "争夺首批中立资源"),
                    List.of("专注对线基本功", "记录敌方关键召唤师技能", "支援前先处理兵线"),
                    List.of("无视兵线盲目打架", "没有视野时过度压线", "为了追击放弃大量资源")
            );
            case "中期" -> new MatchPhaseGuide(
                    normalized,
                    List.of("摧毁外塔并扩大地图控制", "围绕小龙、先锋或男爵前置视野", "通过转线形成局部人数优势"),
                    List.of("在资源刷新前提前回城", "减少无目标的单独行动", "赢下交战后及时转化为塔或中立资源"),
                    List.of("击杀后各自回线", "关键资源刷新时装备未更新", "没有兵线却强行推进")
            );
            case "后期" -> new MatchPhaseGuide(
                    normalized,
                    List.of("保护核心输出", "争夺男爵和远古巨龙", "利用兵线和人数差结束比赛"),
                    List.of("保持团队阵型", "先处理危险边线再接团", "确认关键技能和复活时间后再推进"),
                    List.of("单独进入无视野区域", "追击过深导致阵型脱节", "赢下团战后没有选择结束比赛的路线")
            );
            default -> throw new IllegalArgumentException("不支持的阶段：" + phase + "，可选值：" + SUPPORTED_PHASES);
        };
    }

    @Tool(
            name = "explain_lol_term",
            description = "解释常见英雄联盟术语，并给出简单场景示例和相关术语。"
                    + "适合用户询问补刀、Gank、游走、视野、控线、推线、开团、拉扯或 Carry 等词语。"
    )
    public TermExplanation explainTerm(
            @ToolParam(description = "需要解释的英雄联盟术语") String term
    ) {
        String normalized = normalizeTerm(term);
        return switch (normalized) {
            case "补刀" -> term(normalized, "对小兵完成最后一击，从而获得金币。", "在小兵即将阵亡时攻击，而不是持续无差别攻击兵线。", "对线", "控线");
            case "对线" -> term(normalized, "游戏前期双方英雄围绕兵线进行发育、换血和压制的过程。", "中路玩家一边补刀，一边寻找消耗对手的机会。", "补刀", "换血");
            case "Gank" -> term(normalized, "离开常规发育区域，突然支援某条兵线并尝试击杀或逼退对手。", "打野绕到上路侧后方，与上路队友夹击敌方英雄。", "游走", "反蹲");
            case "游走" -> term(normalized, "离开当前分路去支援其他区域或争夺地图资源。", "中路清完兵线后前往下路，协助队友形成三打二。", "Gank", "支援");
            case "视野" -> term(normalized, "通过守卫、技能和队友位置获取地图信息的能力与范围。", "争夺小龙前先在河道和敌方入口布置守卫。", "控制守卫", "排眼");
            case "控线" -> term(normalized, "通过控制击杀小兵的速度，让兵线停留在对自己更有利的位置。", "只补最后一下，使兵线停在己方防御塔外。", "补刀", "推线");
            case "推线" -> term(normalized, "快速击杀敌方小兵，使己方兵线向敌方防御塔移动。", "准备回城前快速清兵，让敌方防御塔消耗这波小兵。", "控线", "转线");
            case "开团" -> term(normalized, "主动使用控制、位移或其他手段发起团队战斗。", "坦克抓住敌方后排走位失误，使用控制技能发起交战。", "先手", "反开");
            case "拉扯" -> term(normalized, "利用距离、走位和技能冷却反复进退，以更低风险消耗对手。", "远程英雄攻击后后撤，等待技能冷却再重新接近。", "走位", "风筝");
            case "Carry" -> term(normalized, "承担队伍主要胜利贡献，通常表现为持续输出、关键决策或带动比赛节奏。", "发育良好的射手在队友保护下完成团战主要输出。", "核心位", "输出");
            default -> new TermExplanation(
                    term == null ? "" : term.strip(),
                    false,
                    "暂未收录这个术语。",
                    "可换用更常见的中文或英文表达再次查询。",
                    SUPPORTED_TERMS
            );
        };
    }

    private String normalizePosition(String position) {
        String value = normalize(position);
        return switch (value) {
            case "上路", "上单", "top" -> "上路";
            case "打野", "野区", "jungle", "jg" -> "打野";
            case "中路", "中单", "mid", "middle" -> "中路";
            case "下路", "射手", "adc", "bottom", "bot" -> "下路";
            case "辅助", "support", "sup" -> "辅助";
            default -> value;
        };
    }

    private String normalizePhase(String phase) {
        String value = normalize(phase);
        return switch (value) {
            case "前期", "early", "earlygame" -> "前期";
            case "中期", "midgame" -> "中期";
            case "后期", "late", "lategame" -> "后期";
            default -> value;
        };
    }

    private String normalizeTerm(String term) {
        String value = normalize(term);
        Map<String, String> aliases = Map.ofEntries(
                Map.entry("cs", "补刀"),
                Map.entry("抓人", "Gank"),
                Map.entry("gank", "Gank"),
                Map.entry("支援", "游走"),
                Map.entry("roam", "游走"),
                Map.entry("vision", "视野"),
                Map.entry("carry", "Carry")
        );
        return aliases.getOrDefault(value, value);
    }

    private String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT).replace(" ", "");
    }

    private TermExplanation term(String term, String definition, String example, String... relatedTerms) {
        return new TermExplanation(term, true, definition, example, List.of(relatedTerms));
    }

    public record GameOverview(
            String gameType,
            String primaryMap,
            String winCondition,
            List<String> coreLoop,
            List<String> beginnerFocus
    ) {
    }

    public record PositionGuide(
            String position,
            String activityArea,
            List<String> responsibilities,
            List<String> commonChampionClasses,
            List<String> beginnerTips
    ) {
    }

    public record MatchPhaseGuide(
            String phase,
            List<String> primaryObjectives,
            List<String> recommendedActions,
            List<String> commonMistakes
    ) {
    }

    public record TermExplanation(
            String term,
            boolean found,
            String definition,
            String example,
            List<String> relatedTerms
    ) {
    }
}
