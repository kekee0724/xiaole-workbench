package com.xiaole.workbench.vector.service;

import com.xiaole.workbench.vector.dto.VectorDtos.DocInput;
import com.xiaole.workbench.vector.dto.VectorDtos.SeedResult;
import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 演示数据：全部虚构（示例科技/示例云服/示例数据、演示联系人A/B/C、通用岗位与城市薪资）。
 * 与既有模块风格一致：启动时空表自动灌入；POST /api/vector/seed 幂等，非空表不覆盖。
 * 不读取任何本地私人文件，不派发 agent。
 */
@Service
public class VectorSeedService {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String SOURCE = "演示数据";

    private final VectorIndexService indexService;

    public VectorSeedService(VectorIndexService indexService) {
        this.indexService = indexService;
    }

    @PostConstruct
    public void initialize() {
        if (indexService.isEmpty()) {
            SeedResult r = seedIfEmpty();
            System.out.println("[module-vector] initialized demo docs: " + r.seeded()
                    + ", vocab: " + r.vocab());
        } else {
            System.out.println("[module-vector] vector docs already present: " + indexService.count());
        }
    }

    /** 仅空表灌入演示数据；重复调用返回 seeded=0。 */
    @Transactional
    public SeedResult seedIfEmpty() {
        if (!indexService.isEmpty()) {
            return new SeedResult(0, (int) indexService.count(), indexService.vocabSize());
        }
        int seeded = indexService.ingest(demoDocs(), SOURCE).added();
        return new SeedResult(seeded, (int) indexService.count(), indexService.vocabSize());
    }

    private static String at(int hoursAgo) {
        return LocalDateTime.now().minusHours(hoursAgo).truncatedTo(ChronoUnit.MINUTES).format(TS);
    }

    private static List<DocInput> demoDocs() {
        List<DocInput> docs = new ArrayList<>();

        String jd1 = "【虚构示例 JD】Java后端工程师：负责示例业务服务设计与接口开发，熟悉 Spring Boot、MySQL、"
                + "消息队列与单元测试；参与性能优化与文档沉淀。工作地点杭州，演示薪资 15k，支持远程面试。";
        String jd2 = "【虚构示例 JD】全栈开发工程师：负责示例管理后台前后端功能交付，熟悉 React、TypeScript 与 "
                + "REST 接口设计；具备基础数据库建模能力。工作地点深圳，演示薪资 18k，长期项目。";
        String jd3 = "【虚构示例 JD】数据工程师：负责示例数据管道与离线报表建设，熟悉 SQL、ETL 与数据质量校验；"
                + "关注指标口径与可追溯性。工作地点广州，演示薪资 20k，支持远程面试。";
        String jd4 = "【虚构示例 JD】前端开发工程师：负责示例看板组件与交互实现，熟悉 React、Tailwind CSS 与 "
                + "可视化图表；重视响应式布局与可访问性。工作地点杭州，演示薪资 16k。";

        // 会话 1：示例科技 · 演示联系人A · Java后端 · 杭州 · 15k
        docs.add(doc("conv-demo-01", "示例科技", "演示联系人A", "Java后端", "杭州", "15k", jd1,
                "them", 72, "你好，我们这边有一个 Java后端 岗位，工作地点杭州，演示薪资 15k，方便先看一下岗位要求吗？"));
        docs.add(doc("conv-demo-01", "示例科技", "演示联系人A", "Java后端", "杭州", "15k", jd1,
                "me", 71, "你好，方便发一下完整的 JD 和面试流程吗？我这边可以先准备简历。"));
        docs.add(doc("conv-demo-01", "示例科技", "演示联系人A", "Java后端", "杭州", "15k", jd1,
                "them", 70, "JD 已补录，主要考察 Spring Boot、MySQL 索引与接口性能，第一轮是远程面试。"));
        docs.add(doc("conv-demo-01", "示例科技", "演示联系人A", "Java后端", "杭州", "15k", jd1,
                "system", 69, "系统提示：演示会话已创建，聊天记录将在入库时自动脱敏并建立 TF-IDF 稀疏向量索引。"));
        docs.add(doc("conv-demo-01", "示例科技", "演示联系人A", "Java后端", "杭州", "15k", jd1,
                "me", 48, "远程面试约在周四下午可以吗？我想重点聊聊缓存一致性与慢 SQL 优化。"));
        docs.add(doc("conv-demo-01", "示例科技", "演示联系人A", "Java后端", "杭州", "15k", jd1,
                "them", 47, "可以，周四下午安排技术面，面试官会围绕项目经历和 Java后端 基础展开。"));

        // 会话 2：示例云服 · 演示联系人B · 全栈开发 · 深圳 · 18k
        docs.add(doc("conv-demo-02", "示例云服", "演示联系人B", "全栈开发", "深圳", "18k", jd2,
                "them", 60, "您好，示例云服有一个长期项目的全栈开发岗位，深圳，演示薪资 18k，主要做管理后台。"));
        docs.add(doc("conv-demo-02", "示例云服", "演示联系人B", "全栈开发", "深圳", "18k", jd2,
                "me", 59, "了解，前端技术栈是 React 吗？后端接口是 REST 还是别的风格？"));
        docs.add(doc("conv-demo-02", "示例云服", "演示联系人B", "全栈开发", "深圳", "18k", jd2,
                "them", 58, "前端 React 加 TypeScript，后端 Spring Boot 提供 REST 接口，数据库用 MySQL。"));
        docs.add(doc("conv-demo-02", "示例云服", "演示联系人B", "全栈开发", "深圳", "18k", jd2,
                "system", 57, "系统提示：已同步虚构岗位 JD 原文，可在会话顶部查看与编辑。"));
        docs.add(doc("conv-demo-02", "示例云服", "演示联系人B", "全栈开发", "深圳", "18k", jd2,
                "me", 30, "简历已经发过去了，期待深圳 Java 与全栈方向的进一步沟通。"));
        docs.add(doc("conv-demo-02", "示例云服", "演示联系人B", "全栈开发", "深圳", "18k", jd2,
                "them", 29, "收到简历，下周安排远程面试，重点聊 React 组件设计与接口联调经验。"));

        // 会话 3：示例数据 · 演示联系人C · 数据工程 · 广州 · 20k
        docs.add(doc("conv-demo-03", "示例数据", "演示联系人C", "数据工程", "广州", "20k", jd3,
                "them", 96, "示例数据这边在招数据工程，广州，演示薪资 20k，负责示例数据管道与报表。"));
        docs.add(doc("conv-demo-03", "示例数据", "演示联系人C", "数据工程", "广州", "20k", jd3,
                "me", 95, "请问数据质量校验和指标口径是怎么管理的？"));
        docs.add(doc("conv-demo-03", "示例数据", "演示联系人C", "数据工程", "广州", "20k", jd3,
                "them", 94, "我们用 SQL 加 ETL 任务做分层校验，指标口径文档和变更记录都会留档。"));
        docs.add(doc("conv-demo-03", "示例数据", "演示联系人C", "数据工程", "广州", "20k", jd3,
                "system", 93, "系统提示：本会话为虚构演示数据，日期相对服务启动时间生成。"));
        docs.add(doc("conv-demo-03", "示例数据", "演示联系人C", "数据工程", "广州", "20k", jd3,
                "me", 66, "可以安排一次远程面试吗？我想了解离线报表与实时链路的边界。"));
        docs.add(doc("conv-demo-03", "示例数据", "演示联系人C", "数据工程", "广州", "20k", jd3,
                "them", 65, "可以，广州团队支持远程面试，长期项目节奏稳定，稍后同步面试时间。"));

        // 会话 4：示例科技 · 演示联系人C · 前端开发 · 杭州 · 16k
        docs.add(doc("conv-demo-04", "示例科技", "演示联系人C", "前端开发", "杭州", "16k", jd4,
                "them", 40, "示例科技另有一个前端开发岗位，杭州 16k，做数据看板与可视化组件。"));
        docs.add(doc("conv-demo-04", "示例科技", "演示联系人C", "前端开发", "杭州", "16k", jd4,
                "me", 39, "方便介绍下图表库和响应式适配的要求吗？"));
        docs.add(doc("conv-demo-04", "示例科技", "演示联系人C", "前端开发", "杭州", "16k", jd4,
                "them", 38, "React 配 Tailwind CSS，桌面与移动端都要适配，重视可访问性与加载性能。"));
        docs.add(doc("conv-demo-04", "示例科技", "演示联系人C", "前端开发", "杭州", "16k", jd4,
                "me", 12, "简历已更新，期待杭州方向的远程面试安排。"));
        docs.add(doc("conv-demo-04", "示例科技", "演示联系人C", "前端开发", "杭州", "16k", jd4,
                "them", 11, "好的，我们先做简历初筛，通过后约远程面试，感谢关注示例科技。"));

        // 检查记录（sender=log，无会话归属，出现在「全部最近记录」）
        docs.add(log(20, "检查记录：已完成演示语料入库，中文单字/bigram/trigram 与英文数字词分词正常，TF-IDF 索引已重建。"));
        docs.add(log(8, "检查记录：入库脱敏规则生效，手机号、身份证、邮箱与长号码统一打码；cyrb53 去重键可用。"));
        docs.add(log(2, "检查记录：当前为虚构演示库，覆盖 them/me/system/log 四种发送方，可直接在上方检索示例科技、杭州 15k、远程面试。"));
        return docs;
    }

    private static DocInput doc(String conv, String company, String contact, String job,
                                String city, String salary, String jd,
                                String sender, int hoursAgo, String text) {
        return new DocInput(SOURCE, conv, company, contact, job, city, salary, jd, sender,
                at(hoursAgo), text);
    }

    private static DocInput log(int hoursAgo, String text) {
        return new DocInput(SOURCE, null, null, null, null, null, null, null, "log", at(hoursAgo), text);
    }
}
