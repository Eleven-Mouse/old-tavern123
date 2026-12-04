package co.yixiang.yshop.module.order.service.production;

import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.app.production.ProductionRequest;
import co.yixiang.yshop.module.order.controller.app.production.TableProductionRequest;
import co.yixiang.yshop.module.order.controller.app.production.TableServingRequest;
import co.yixiang.yshop.module.order.controller.app.production.ServingRequest;
import co.yixiang.yshop.module.order.dal.dataobject.production.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.production.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.service.dineorder.DineBatchService;
import co.yixiang.yshop.module.order.service.dineorder.DineSettlementGuard;
import co.yixiang.yshop.module.store.api.table.TableBillContextApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class DineTableProductionService {
    private final StoreOrderMapper orders;
    private final StoreOrderCartInfoMapper items;
    private final DineProductionMapper production;
    private final DineProductionBulkRequestMapper requests;
    private final TableRuntimeApi tables;
    private final TableBillContextApi sessions;
    private final DineBatchService batches;
    private final DineProductionService progress;
    private final PermissionApi permissions;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;

    public DineTableProductionService(StoreOrderMapper orders, StoreOrderCartInfoMapper items,
            DineProductionMapper production, DineProductionBulkRequestMapper requests,
            TableRuntimeApi tables, TableBillContextApi sessions, DineBatchService batches,
            DineProductionService progress, PermissionApi permissions, ObjectMapper json,
            PlatformTransactionManager manager) {
        this.orders = orders; this.items = items; this.production = production; this.requests = requests;
        this.tables = tables; this.sessions = sessions; this.batches = batches; this.progress = progress;
        this.permissions = permissions; this.json = json;
        transaction = new TransactionTemplate(manager);
        // 幂等查询不能令后续锁桌后的范围读取停留在旧 MVCC 快照。
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record Line(Long orderId, int stateVersion, Long itemId, Long batchId, int batchState,
                       String title, String spec, String remark, int number, int pending, int making,
                       int ready, Integer served, Integer waitingToServe, boolean eligible) {}
    public record OrderVersion(Long orderId, int stateVersion, int state) {}
    public record Context(Long requestedTableId, Long tableId, String tableCode, Long businessSessionId,
                          List<Long> tableGroup, List<OrderVersion> orders, List<Line> lines,
                          String contextRevision, long generatedAt, int waitingConfirmation,
                          int pending, int making, Integer waitingToServe, String disabledReason) {}
    public record CompletedLine(Long orderId, Long itemId, int quantity) {}
    public record ServingContext(Long businessSessionId, String contextRevision, Integer waitingToServe,
                                 String disabledReason) {}
    public record Result(String requestId, String action, Long tableId, String tableCode, Long businessSessionId,
                         Long operatorId, String completedTime, int quantity, List<CompletedLine> lines) {}
    private record Scope(Context context, List<StoreOrderDO> orders) {}

    public Context context(Long tableId) {
        LoginUser user = employee();
        return transaction.execute(status -> scope(tableId, user).context());
    }

    public Result result(String requestId) {
        LoginUser user = employee();
        DineProductionBulkRequestDO row = requests.findRequest(requestId);
        if (row == null) return null;
        authorizeResult(row, user);
        return readResult(row);
    }

    public Result progress(Long tableId, TableProductionRequest request) {
        LoginUser user = employee();
        if (!"START".equals(request.getAction()) && !"READY".equals(request.getAction())) {
            throw new ServiceException(400, "制作动作无效");
        }
        return progress(tableId, request, user, false);
    }

    public ServingContext servingContext(Long tableId) {
        LoginUser user = servingEmployee();
        return transaction.execute(status -> {
            Context current = scope(tableId, user, true).context();
            return new ServingContext(current.businessSessionId(), current.contextRevision(),
                    current.waitingToServe(), current.disabledReason());
        });
    }

    public Result serve(Long tableId, TableServingRequest request) {
        LoginUser user = servingEmployee();
        var operation = new TableProductionRequest();
        operation.setAction("SERVE");
        operation.setBusinessSessionId(request.getBusinessSessionId());
        operation.setContextRevision(request.getContextRevision());
        operation.setRequestId(request.getRequestId());
        return progress(tableId, operation, user, true);
    }

    private Result progress(Long tableId, TableProductionRequest request, LoginUser user, boolean serving) {
        String hash = DigestUtil.sha256Hex(tableId + ":" + encode(request));
        try {
            return transaction.execute(status -> {
                Result previous = replay(request, hash, user);
                if (previous != null) return previous;
                Scope scope = scope(tableId, user, serving);
                previous = replay(request, hash, user);
                if (previous != null) return previous;
                Context current = scope.context();
                if (!Objects.equals(request.getBusinessSessionId(), current.businessSessionId())
                        || !Objects.equals(request.getContextRevision(), current.contextRevision())) conflict();
                if (!current.disabledReason().isEmpty()) throw new ServiceException(409, current.disabledReason());
                if (serving && current.waitingToServe() == null) {
                    throw new ServiceException(409, "历史上桌数量待核对");
                }
                List<Line> targets = current.lines().stream().filter(Line::eligible)
                        .filter(line -> quantity(line, request.getAction()) > 0).toList();
                if (targets.isEmpty()) throw new ServiceException(409, "当前没有可操作商品，请刷新核对");
                List<CompletedLine> completed = new ArrayList<>();
                for (Line line : targets) {
                    completed.add(new CompletedLine(line.orderId(), line.itemId(), quantity(line, request.getAction())));
                }
                applyChanges(scope, targets, request, user.getId(), serving);
                var now = LocalDateTime.now();
                var result = new Result(request.getRequestId(), request.getAction(), current.tableId(), current.tableCode(),
                        current.businessSessionId(), user.getId(), now.toString(), completed.stream().mapToInt(CompletedLine::quantity).sum(), completed);
                var row = new DineProductionBulkRequestDO();
                row.setRequestId(request.getRequestId()); row.setRequestHash(hash); row.setOperatorId(user.getId());
                row.setShopId(sessions.current(tableId).shopId()); row.setTableId(tableId);
                row.setBusinessSessionId(current.businessSessionId()); row.setAction(request.getAction());
                row.setQuantity(result.quantity()); row.setScopeJson(encode(current)); row.setCompletedTime(now); row.setResultJson(encode(result));
                requests.insert(row);
                return result;
            });
        } catch (DuplicateKeyException | TransientDataAccessException failure) {
            // 写事务已完整退出，才允许读取并发成功请求；不能在回滚中的事务继续提交。
            Result previous = replay(request, hash, user);
            if (previous != null) return previous;
            throw failure;
        }
    }

    private Scope scope(Long tableId, LoginUser user) {
        return scope(tableId, user, false);
    }

    private Scope scope(Long tableId, LoginUser user, boolean serving) {
        List<TableRuntimeApi.TableState> locked = tables.lockTableGroup(tableId);
        TableBillContextApi.Context context = sessions.current(tableId);
        authorizeShop(user, context.shopId());
        if (locked.stream().noneMatch(table -> Objects.equals(table.id(), context.tableId()))) conflict();
        List<Long> group = locked.stream().map(TableRuntimeApi.TableState::id).sorted().toList();
        List<StoreOrderDO> active = orders.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getTableId, context.tableId()).eq(StoreOrderDO::getShopId, context.shopId())
                .eq(StoreOrderDO::getDineType, 1).between(StoreOrderDO::getOrderState, 10, 60)
                .orderByAsc(StoreOrderDO::getId).last("FOR UPDATE"));
        if (serving) {
            boolean viewAll = permissions.hasAnyPermissions(user.getId(), "order:dine-order:query-all");
            active = active.stream().filter(DineBatchService::enabled)
                    .filter(order -> viewAll || Objects.equals(user.getId(), order.getServerId())).toList();
        }
        if (active.stream().anyMatch(order -> !Objects.equals(context.sessionId(), order.getTableSessionId()))) {
            throw new ServiceException(409, "本桌订单营业会话待核对，请联系管理员");
        }
        List<OrderVersion> versions = new ArrayList<>();
        List<Line> lines = new ArrayList<>();
        String disabled = context.sessionId() == null ? "本桌尚未开台或已清台" : "";
        for (StoreOrderDO order : active) {
            if (order.getStateVersion() == null) conflict();
            versions.add(new OrderVersion(order.getId(), order.getStateVersion(), order.getOrderState()));
            if (order.getOrderState() >= 60 || Integer.valueOf(1).equals(order.getPaid()) || DineSettlementGuard.locked(order)) {
                disabled = serving ? "本桌正在结账或收款结果待核实，不能确认上桌" : "本桌正在结账或收款结果待核实，不能操作制作";
            }
            Map<Long, DineOrderBatchDO> batchMap = new HashMap<>();
            if (DineBatchService.enabled(order)) batches.list(order.getId()).forEach(batch -> batchMap.put(batch.getId(), batch));
            Map<Long, DineProductionDO> rows = new HashMap<>();
            production.selectList(DineProductionDO::getOrderId, order.getId()).forEach(row -> rows.put(row.getItemId(), row));
            for (StoreOrderCartInfoDO item : items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                    .eq(StoreOrderCartInfoDO::getOid, order.getId()).gt(StoreOrderCartInfoDO::getNumber, 0)
                    .orderByAsc(StoreOrderCartInfoDO::getId))) {
                int batchState = order.getOrderState();
                if (DineBatchService.enabled(order)) {
                    DineOrderBatchDO batch = batchMap.get(item.getBatchId());
                    if (batch == null || batch.getState() == null) throw new ServiceException(409, "商品点单批次待核对");
                    batchState = batch.getState();
                }
                DineProductionDO row = rows.get(item.getId());
                ProductionCounts counts = counts(order, item, row, batchState);
                Integer served = row == null ? null : row.getServed();
                Integer waiting = served != null && served >= 0 && served <= counts.ready() ? counts.ready() - served : null;
                boolean eligible = batchState >= 20 && batchState < 50 && order.getOrderState() < 60
                        && (DineBatchService.enabled(order) || order.getOrderState() == 20 || order.getOrderState() == 30)
                        && !Integer.valueOf(1).equals(order.getPaid()) && !DineSettlementGuard.locked(order);
                lines.add(new Line(order.getId(), order.getStateVersion(), item.getId(), item.getBatchId(), batchState,
                        item.getTitle(), item.getSpec(), remark(item.getCartInfo()), item.getNumber(), counts.pending(), counts.making(),
                        counts.ready(), served, waiting, eligible));
            }
        }
        String revision = DigestUtil.sha256Hex(encode(Arrays.asList(tableId, context, group, versions, lines, disabled)));
        int confirmation = lines.stream().filter(line -> line.batchState() == 10).mapToInt(Line::number).sum();
        int pending = lines.stream().filter(Line::eligible).mapToInt(Line::pending).sum();
        int making = lines.stream().filter(Line::eligible).mapToInt(Line::making).sum();
        Integer waiting = lines.stream().anyMatch(line -> line.ready() > 0 && line.waitingToServe() == null) ? null
                : lines.stream().filter(line -> line.waitingToServe() != null).mapToInt(Line::waitingToServe).sum();
        return new Scope(new Context(tableId, context.tableId(), context.tableCode(), context.sessionId(), group, versions,
                lines, revision, System.currentTimeMillis(), confirmation, pending, making, waiting, disabled), active);
    }

    private ProductionCounts counts(StoreOrderDO order, StoreOrderCartInfoDO item, DineProductionDO row, int batchState) {
        if (row == null) {
            if (batchState >= 30 && (DineBatchService.enabled(order) || batchState < 40))
                throw new ServiceException(409, "历史制作数量待核对，不能整桌操作");
            if (batchState >= 40) return ProductionCounts.of(item.getNumber(), 0, item.getNumber());
            if (item.getMadeTime() != null || item.getMakerId() != null || item.getServedTime() != null) conflict();
            return ProductionCounts.of(item.getNumber(), 0, 0);
        }
        if (!Objects.equals(row.getOrderId(), order.getId()) || !Objects.equals(row.getProductId(), item.getProductId())
                || !Objects.equals(row.getSpec(), Objects.toString(item.getSpec(), ""))
                || row.getMaking() == null || row.getReady() == null || row.getMaking() < 0 || row.getReady() < 0
                || (long) row.getMaking() + row.getReady() > item.getNumber()
                || row.getServed() != null && (row.getServed() < 0 || row.getServed() > row.getReady())) {
            throw new ServiceException(409, "制作明细与数量待核对，不能整桌操作");
        }
        return ProductionCounts.of(item.getNumber(), row.getMaking(), row.getReady());
    }

    private String remark(String value) {
        if (value == null || value.isBlank()) return "";
        try {
            String text = value.trim();
            if (text.startsWith("{")) {
                var node = json.readTree(text);
                text = node.path("remark").asText(node.path("mark").asText(""));
            } else if (text.startsWith("[")) return "";
            return text.replaceAll("\\d{7,}", "***");
        } catch (Exception failure) { return ""; }
    }

    private int quantity(Line line, String action) {
        if ("START".equals(action)) return line.pending();
        if ("READY".equals(action)) return line.making();
        if ("SERVE".equals(action)) return Objects.requireNonNullElse(line.waitingToServe(), 0);
        throw new ServiceException(400, "制作动作无效");
    }

    private LoginUser employee() {
        LoginUser user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())
                || !permissions.hasAnyPermissions(user.getId(), "order:dine-order:production")
                || !permissions.hasAnyPermissions(user.getId(), "order:dine-order:query-all")) {
            throw new ServiceException(403, "没有整桌出品权限，请使用调酒师个人账号");
        }
        return user;
    }

    private LoginUser servingEmployee() {
        LoginUser user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())
                || !(permissions.hasAnyPermissions(user.getId(), "order:dine-order:serve")
                     || permissions.hasAnyPermissions(user.getId(), "order:dine-order:operate"))) {
            throw new ServiceException(403, "没有上桌操作权限");
        }
        return user;
    }

    private void applyChanges(Scope scope, List<Line> targets, TableProductionRequest request, Long operator, boolean serving) {
        Map<Long, List<ProductionRequest>> makingChanges = new LinkedHashMap<>();
        Map<Long, List<ServingRequest>> servingChanges = new LinkedHashMap<>();
        for (Line line : targets) {
            String id = "bulk-" + UUID.nameUUIDFromBytes((request.getRequestId() + ":" + line.orderId()
                    + ":" + line.itemId()).getBytes(StandardCharsets.UTF_8));
            if (serving) {
                var change = new ServingRequest();
                change.setItemId(line.itemId()); change.setQuantity(quantity(line, request.getAction()));
                change.setExpectedVersion(line.stateVersion()); change.setRequestId(id);
                servingChanges.computeIfAbsent(line.orderId(), key -> new ArrayList<>()).add(change);
            } else {
                var change = new ProductionRequest();
                change.setItemId(line.itemId()); change.setAction(request.getAction());
                change.setQuantity(quantity(line, request.getAction())); change.setExpectedVersion(line.stateVersion()); change.setRequestId(id);
                makingChanges.computeIfAbsent(line.orderId(), key -> new ArrayList<>()).add(change);
            }
        }
        for (StoreOrderDO order : scope.orders()) {
            if (servingChanges.containsKey(order.getId())) progress.serveTableLocked(order, operator, servingChanges.get(order.getId()));
            if (makingChanges.containsKey(order.getId())) progress.produceTableLocked(order, operator, makingChanges.get(order.getId()));
        }
    }

    private void authorizeShop(LoginUser user, Long shopId) {
        if (shopId == null || user.getShopId() != null && user.getShopId() > 0 && !user.getShopId().equals(shopId)) {
            throw new ServiceException(403, "不能操作该店铺的制作记录");
        }
    }

    private void authorizeResult(DineProductionBulkRequestDO row, LoginUser user) {
        if (!Objects.equals(row.getOperatorId(), user.getId())) throw new ServiceException(403, "请使用原员工身份核对请求");
        authorizeShop(user, row.getShopId());
    }

    private Result replay(TableProductionRequest request, String hash, LoginUser user) {
        DineProductionBulkRequestDO row = requests.findRequest(request.getRequestId());
        if (row == null) return null;
        authorizeResult(row, user);
        if (!hash.equals(row.getRequestHash())) throw new ServiceException(409, "请求编号已用于其他操作，请核对原请求");
        return readResult(row);
    }

    private Result readResult(DineProductionBulkRequestDO row) {
        try { return json.readValue(row.getResultJson(), Result.class); }
        catch (Exception failure) { throw new IllegalStateException("出品请求结果无法读取，请核对审计记录", failure); }
    }

    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (Exception failure) { throw new IllegalStateException("整桌制作请求序列化失败", failure); }
    }

    private static void conflict() { throw new ServiceException(409, "桌台或商品内容已变化，请刷新核对后重试"); }
}
