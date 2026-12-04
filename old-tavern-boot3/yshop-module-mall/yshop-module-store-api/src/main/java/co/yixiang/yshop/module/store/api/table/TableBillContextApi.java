package co.yixiang.yshop.module.store.api.table;

/** 当前开台范围，只读查询不得创建营业会话。 */
public interface TableBillContextApi {
    Context current(Long tableId);

    /** 只读账单上下文：凭证只能读取绑定的营业会话；关闭的并桌凭证、无法可靠绑定的历史凭证返回 null。 */
    Context billContextByToken(Long tableId, String token);
    record Context(Long tableId, Long shopId, String tableCode, Long sessionId) {}
}
