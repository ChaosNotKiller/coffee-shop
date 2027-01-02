package com.xingchen.coffeeshop.agent.service;

import com.xingchen.coffeeshop.entity.SpecGroup;
import com.xingchen.coffeeshop.entity.SpecOption;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

// 对可以明确判断的条件做校验，商品和规格仍从本店菜单读取。
class DraftRules {
    private static final Pattern LIMIT = Pattern.compile(
            "(?:预算(?:是|为)?|最多|不超过|不能超过|不超|上限)\\s*[￥¥]?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:元|块)"
                    + "|(\\d+(?:\\.\\d+)?)\\s*(?:元|块)(?:钱)?\\s*(?:以内|以下|封顶|之内)");
    private static final Pattern QUANTITY = Pattern.compile("(\\d+)\\s*杯");

    static BigDecimal budget(String text) {
        Matcher m = LIMIT.matcher(text);
        if (!m.find()) return null;
        return new BigDecimal(m.group(1) != null ? m.group(1) : m.group(2));
    }

    static boolean onlyAsk(String text) {
        return text.matches("(?s).*(只问|只查|只想看|只看看|只看|只询价|先看看|不要点|不点单|先不点|有什么可以选|有哪些可选|可选项有哪些|不要生成|先别下单|多少钱|什么价|怎么卖|价格是多少).*");
    }

    static boolean discard(String text) {
        if (text.matches("(?s).*(不要|不用|别)(撤|清|删|取消|放弃).*")) return false;
        return text.matches("(?s).*草稿(给我|先)?(撤掉|撤回|撤销|清掉|清除|删除|取消|放弃)[吧了。！! ]*")
                || text.matches("(?s).*(撤掉|撤回|撤销|清掉|清除|删除|取消|放弃|不要)(这份|这个|当前|刚才的|我的|上一个|上一份)?草稿[吧了。！! ]*")
                || text.matches("(?:算了[，, ]*)?(?:不点了|不要了|先不买了|这杯不要了|算了)[吧。！! ]*");
    }

    static String normalize(String text) {
        return text.replace("半糖", "五分糖").replace("不加糖", "无糖")
                .replace("别给我", "不要").replace("不想要", "不要");
    }

    static String options(List<SpecGroup> groups) {
        return groups.stream().map(g -> g.getName() + "（" + g.getOptions().stream()
                        .map(SpecOption::getLabel).collect(Collectors.joining("、")) + "）")
                .collect(Collectors.joining("，"));
    }

    static boolean coffeeName(String text) {
        return text.matches(".*(咖啡|拿铁|浓缩|美式|卡布奇诺|摩卡|馥芮白).*");
    }

    static String unsupported(String text, List<SpecGroup> groups) {
        Matcher m = QUANTITY.matcher(text);
        while (m.find()) {
            if (new BigDecimal(m.group(1)).compareTo(BigDecimal.valueOf(99)) > 0 || m.group(1).matches("0+")) {
                return "每种商品每种规格一次可点 1～99 杯。请调整数量后再试。";
            }
        }
        for (String label : List.of("少冰", "去冰", "常温", "超大杯")) {
            if (text.contains(label) && groups.stream().flatMap(g -> g.getOptions().stream())
                    .noneMatch(o -> label.equals(o.getLabel()))) {
                return "当前规格里没有“" + label + "”，不会替你改成别的选项。可选" + options(groups) + "。你想怎么选？";
            }
        }
        return null;
    }

    static boolean needsDraft(String text, String previous) {
        if (onlyAsk(text)) return false;
        return text.matches("(?s).*(来一|来杯|来两|来\\d|要一|要两|我要|帮我点|点一|点两|下单|生成草稿|做一杯|换成|改成|改为).*")
                || (!previous.isBlank() && text.matches("(?s).*(杯|糖|热的|冰的|备注).*")
                    && (previous.contains("规格") || previous.contains("草稿") || previous.contains("杯型")));
    }

    // 只放行能完整识别的简单代选，不丢掉预算、忌口或多杯限制。
    static boolean openCup(String text) {
        String rest = text.replaceAll("[\\s，。！、,!?？]", "")
                .replaceAll("你帮我选|帮我选|你来选|帮我挑|你决定|其他随便|其余随便|随便|随意|推荐|帮我|我想要|我想|给我|我要|请|想喝|点单|来|点|一杯|一个|1杯|杯|咖啡|饮品|吧|呀", "");
        return rest.isEmpty();
    }

    // 未拿到结构化草稿时，不能保留模型臆造的成功状态或操作入口。
    static boolean impliesCard(String reply) {
        String text = reply.replaceAll("[\\s*#_「」“”【】]", "");
        return text.matches(".*(加[入到]?购物车|加购|新开一单|新开订单|单独下单|确认下单|订单卡片|草稿卡片|下方卡片|点击.{0,10}按钮"
                + "|选好了|已经选|选的是|为您挑|帮你配好|一起结算|按推荐自选|已.{0,10}(选好|选了|选择|生成|准备|配好|做好|搭配|配置|更新|下单|提交)|代您(付款|支付)"
                + "|(为您|为你|帮您|帮你).{0,8}(选|挑|配|搭|做|准备|生成)"
                + "|(草稿|订单).{0,6}(已备好|已完成|已生成|待确认)|这是按推荐自选的).*");
    }

    static boolean isClarification(String reply) {
        return reply.matches("(?s).*(请选择|请问|还需要|还缺|补充|想要|哪种|哪款|哪一|请提供|请告诉|不能满足|没有|不支持|无法|暂无).*");
    }
}
