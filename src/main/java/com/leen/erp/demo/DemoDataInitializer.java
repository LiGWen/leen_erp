package com.leen.erp.demo;

import com.leen.erp.common.MoneyUtils;
import com.leen.erp.common.TenantContext;
import com.leen.erp.finance.Account;
import com.leen.erp.finance.FinanceService;
import com.leen.erp.finance.LedgerService;
import com.leen.erp.inventory.InventoryService;
import com.leen.erp.masterdata.PartnerService;
import com.leen.erp.masterdata.ProductService;
import com.leen.erp.masterdata.Warehouse;
import com.leen.erp.masterdata.WarehouseService;
import com.leen.erp.production.ProductionService;
import com.leen.erp.purchase.PurchaseOrderService;
import com.leen.erp.sales.SalesOrderService;
import com.leen.erp.security.Role;
import com.leen.erp.security.UserAccount;
import com.leen.erp.security.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 演示数据初始化器：首次启动时写入一套完整、可追溯的经营数据（主数据、期初、采购、生产、销售、收付款、凭证）。
 * 生产部署可设置 leen.demo.enabled=false，仅初始化管理员账号。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoDataInitializer implements ApplicationRunner {
    public static final String DEMO_PASSWORD = "Leen@2026";
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PartnerService partnerService;
    private final ProductService productService;
    private final WarehouseService warehouseService;
    private final ProductionService productionService;
    private final PurchaseOrderService purchaseOrderService;
    private final SalesOrderService salesOrderService;
    private final InventoryService inventoryService;
    private final FinanceService financeService;
    private final LedgerService ledgerService;
    private final com.leen.erp.inventory.StockMovementRepository movementRepository;
    private final com.leen.erp.purchase.PurchaseOrderRepository purchaseOrderRepository;
    private final com.leen.erp.sales.SalesOrderRepository salesOrderRepository;
    private final com.leen.erp.production.WorkOrderRepository workOrderRepository;

    @Value("${leen.demo.enabled:true}")
    private boolean demoEnabled;

    private final Map<String, Long> warehouseIds = new HashMap<>();
    private final Map<String, Long> partnerIds = new HashMap<>();
    private final Map<String, Long> productIds = new HashMap<>();
    private final Map<String, Long> bomIds = new HashMap<>();
    private LocalDate today;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            log.info("检测到已有数据，跳过演示数据初始化");
            return;
        }
        TenantContext.setTenantId("leen");
        try {
            seedUsers();
            if (!demoEnabled) {
                log.info("leen.demo.enabled=false，仅初始化管理员账号");
                return;
            }
            today = LocalDate.now();
            seedWarehouses();
            seedPartners();
            seedProducts();
            seedBoms();
            seedOpeningStock();
            seedPurchases();
            seedProduction();
            seedSales();
            backfillMovementDates();
            log.info("Leen ERP 演示数据初始化完成：管理员 admin / {}，租户 leen", DEMO_PASSWORD);
        } finally {
            TenantContext.clear();
        }
    }

    private void seedUsers() {
        List<UserAccount> users = new ArrayList<>();
        users.add(user("admin", "林知远", Role.ADMIN, "总裁办", "admin@leen-erp.cn", "13800000001"));
        users.add(user("sales", "苏晚晴", Role.SALES, "销售部", "sales@leen-erp.cn", "13800000002"));
        users.add(user("buyer", "周启明", Role.PURCHASE, "采购部", "buyer@leen-erp.cn", "13800000003"));
        users.add(user("finance", "沈清禾", Role.FINANCE, "财务部", "finance@leen-erp.cn", "13800000004"));
        users.add(user("warehouse", "陈野", Role.WAREHOUSE, "仓储部", "warehouse@leen-erp.cn", "13800000005"));
        users.add(user("planner", "顾南舟", Role.PRODUCTION, "生产计划部", "planner@leen-erp.cn", "13800000006"));
        users.add(user("viewer", "方知行", Role.VIEWER, "战略发展部", "viewer@leen-erp.cn", "13800000007"));
        userRepository.saveAll(users);
    }

    private UserAccount user(String username, String displayName, Role role, String department, String email, String phone) {
        UserAccount user = new UserAccount();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(DEMO_PASSWORD));
        user.setDisplayName(displayName);
        user.setRoleCode(role.name());
        user.setDepartment(department);
        user.setEmail(email);
        user.setPhone(phone);
        user.setEnabled(true);
        return user;
    }

    private void seedWarehouses() {
        Warehouse sh = warehouseService.create(new WarehouseService.WarehouseRequest("WH-SH", "上海中心仓", "上海市青浦区华新镇华志路 168 号", "陈野", "021-60000001", true, "ACTIVE", "成品与原材料主仓，承担华东区域交付"));
        Warehouse sz = warehouseService.create(new WarehouseService.WarehouseRequest("WH-SZ", "苏州分仓", "苏州市工业园区星湖街 328 号", "许宁", "0512-60000002", false, "ACTIVE", "苏南区域前置仓"));
        warehouseIds.put(sh.getCode(), sh.getId());
        warehouseIds.put(sz.getCode(), sz.getId());
    }

    private void seedPartners() {
        partner("CUSTOMER", "C1001", "星海科技有限公司", "星海科技", "张明远", "13812340001", "zhang.my@xinghai.example", "上海市浦东新区张江路 88 号", "91310115MA1XH00101", 800000, 30, "A");
        partner("CUSTOMER", "C1002", "远景智能装备有限公司", "远景智能", "李婧", "13812340002", "li.jing@yuanjing.example", "苏州市工业园区苏虹东路 66 号", "91320594MA1YJ00202", 600000, 30, "A");
        partner("CUSTOMER", "C1003", "云帆物联网科技有限公司", "云帆物联", "王浩然", "13812340003", "wang.hr@yunfan.example", "杭州市滨江区江南大道 588 号", "91330108MA2YF00303", 450000, 45, "B");
        partner("CUSTOMER", "C1004", "恒泰工业自动化有限公司", "恒泰自动化", "赵敏", "13812340004", "zhao.min@hengtai.example", "无锡市新吴区菱湖大道 200 号", "91320214MA1HT00404", 500000, 30, "A");
        partner("CUSTOMER", "C1005", "蓝鲸数据服务有限公司", "蓝鲸数据", "刘洋", "13812340005", "liu.yang@lanjing.example", "南京市建邺区江东中路 369 号", "91320105MA1LJ00505", 300000, 15, "B");
        partner("CUSTOMER", "C1006", "华东电子信息有限公司", "华东电子", "陈静", "13812340006", "chen.jing@hd-elec.example", "合肥市高新区望江西路 800 号", "91340100MA2HD00606", 700000, 60, "A");
        partner("CUSTOMER", "C1007", "北辰新能源科技有限公司", "北辰新能源", "孙磊", "13812340007", "sun.lei@beichen.example", "常州市武进区科教城 5 号楼", "91320412MA1BC00707", 350000, 30, "B");
        partner("CUSTOMER", "C1008", "禾木智慧农业有限公司", "禾木农业", "周婷", "13812340008", "zhou.ting@hemu.example", "嘉兴市南湖区亚太路 1352 号", "91330402MA2HM00808", 200000, 15, "C");
        partner("SUPPLIER", "S2001", "华芯电子科技有限公司", "华芯电子", "吴刚", "13912340001", "wugang@huaxin.example", "深圳市宝安区新安街道留仙一路 2 号", "91440300MA5HX00101", 0, 30, "A");
        partner("SUPPLIER", "S2002", "精工结构件有限公司", "精工结构件", "郑丽", "13912340002", "zhengli@jinggong.example", "昆山市玉山镇中华园西路 1888 号", "91320583MA1JG00202", 0, 30, "A");
        partner("SUPPLIER", "S2003", "恒能电源有限公司", "恒能电源", "冯涛", "13912340003", "fengtao@hengneng.example", "东莞市松山湖园区工业北路 6 号", "91441900MA4HN00303", 0, 45, "B");
        partner("SUPPLIER", "S2004", "优包包装材料有限公司", "优包包装", "何静", "13912340004", "hejing@youbao.example", "苏州市吴江区黎里镇汾湖大道 558 号", "91320509MA1YB00404", 0, 30, "B");
        partner("SUPPLIER", "S2005", "微感传感技术有限公司", "微感传感", "高峰", "13912340005", "gaofeng@weigan.example", "无锡市滨湖区滴翠路 100 号", "91320211MA1WG00505", 0, 30, "A");
    }

    private void partner(String type, String code, String name, String shortName, String contact, String phone, String email,
                         String address, String taxNo, int creditLimit, int settlementDays, String rating) {
        PartnerService.PartnerDto dto = partnerService.create(new PartnerService.PartnerRequest(type, code, name, shortName, contact, phone,
                email, address, taxNo, BigDecimal.valueOf(creditLimit), settlementDays, rating, "ACTIVE", null));
        partnerIds.put(dto.code(), dto.id());
    }

    private void seedProducts() {
        product("RM-PCBA01", "PCBA 主控板", "原材料", "ARM Cortex-A53 / 4G Cat.1", "件", "GOODS", 180, 160, 120, 0.13, 120, 900, null);
        product("RM-CASE01", "铝合金外壳组件", "原材料", "IP65 防护 / 阳极氧化", "件", "GOODS", 65, 50, 38, 0.13, 100, 800, null);
        product("RM-PWR01", "12V 电源适配器", "原材料", "12V 2A / 国标插头", "件", "GOODS", 38, 30, 22, 0.13, 150, 1200, null);
        product("RM-PACK01", "环保包装材料", "原材料", "牛皮纸箱 + 防静电袋 + 缓冲棉", "套", "GOODS", 15, 12, 8, 0.13, 200, 1600, null);
        product("RM-SENS01", "高精度传感模组", "原材料", "温湿度 / 振动 / LoRa 三合一", "件", "GOODS", 320, 260, 210, 0.13, 80, 500, null);
        product("RM-ANT01", "4G 天线组件", "原材料", "SMA 接口 / 高增益", "件", "GOODS", 28, 22, 15, 0.13, 60, 500, null);
        product("FG-GW100", "智能网关 Lite", "成品网关", "4G / 双网口 / 边缘采集", "台", "GOODS", 499, 380, 188, 0.13, 45, 200, "主力走量型号，适用于设备联网与能耗采集场景");
        product("FG-SN200", "工业传感器 Pro", "成品传感", "温湿度 / 振动 / LoRa", "台", "GOODS", 899, 680, 376, 0.13, 25, 120, "面向预测性维护的高精度传感终端");
        product("FG-RT300", "工业路由器 4G", "成品路由", "全网通 / VPN / 双卡备份", "台", "GOODS", 1299, 980, 203, 0.13, 15, 80, "适用于产线远程运维与门店组网");
        product("FG-EDGE500", "边缘计算盒子", "成品网关", "四核 / 8G / 64G / 双千兆", "台", "GOODS", 2599, 1980, 680, 0.13, 5, 50, "高毛利新品，适合边缘 AI 推理场景");
        product("FG-GW200", "智能网关 Pro", "成品网关", "千兆 / Wi-Fi6 / 边缘计算", "台", "GOODS", 799, 620, 268, 0.13, 20, 100, "GW100 升级型号");
        product("FG-ACC01", "工业串口转换器", "配件", "RS485 / RS232 转以太网", "台", "GOODS", 189, 120, 65, 0.13, 25, 130, null);
        product("SV-CLOUD1", "云平台年度授权", "服务", "设备接入 / 数据看板 / 告警", "年", "SERVICE", 3600, 0, 0, 0.06, 0, 0, "按设备数量分档，可续费");
        product("SV-IMPL01", "安装实施服务", "服务", "现场安装 / 联调 / 验收", "次", "SERVICE", 1800, 0, 0, 0.06, 0, 0, null);
        product("SV-DEBUG01", "远程调试服务", "服务", "远程配置 / 故障排查", "次", "SERVICE", 600, 0, 0, 0.06, 0, 0, null);
        product("SV-TRAIN01", "管理员培训", "服务", "2 小时线上培训 + 操作手册", "场", "SERVICE", 1200, 0, 0, 0.06, 0, 0, null);
    }

    private void product(String sku, String name, String category, String spec, String unit, String type, double salePrice,
                         double purchasePrice, double standardCost, double taxRate, double safetyStock, double maxStock, String remark) {
        ProductService.ProductDto dto = productService.create(new ProductService.ProductRequest(sku, name, category, spec, unit, type,
                BigDecimal.valueOf(salePrice), BigDecimal.valueOf(purchasePrice), BigDecimal.valueOf(standardCost), BigDecimal.valueOf(taxRate),
                BigDecimal.valueOf(safetyStock), BigDecimal.valueOf(maxStock), "ACTIVE", remark));
        productIds.put(dto.sku(), dto.id());
    }

    private void seedBoms() {
        bom("BOM-GW100", "FG-GW100", "V1.0", "智能网关 Lite 标准配置", List.of(line("RM-PCBA01", 1), line("RM-CASE01", 1), line("RM-PWR01", 1), line("RM-PACK01", 1)));
        bom("BOM-SN200", "FG-SN200", "V1.0", "工业传感器 Pro 标准配置", List.of(line("RM-SENS01", 1), line("RM-PCBA01", 1), line("RM-CASE01", 1), line("RM-PACK01", 1)));
        bom("BOM-RT300", "FG-RT300", "V1.0", "工业路由器 4G 标准配置", List.of(line("RM-PCBA01", 1), line("RM-CASE01", 1), line("RM-ANT01", 1), line("RM-PWR01", 1), line("RM-PACK01", 1)));
    }

    private ProductionService.BomLineRequest line(String sku, double qty) {
        return new ProductionService.BomLineRequest(productIds.get(sku), BigDecimal.valueOf(qty));
    }

    private void bom(String code, String productSku, String version, String remark, List<ProductionService.BomLineRequest> lines) {
        ProductionService.BomView view = productionService.createBom(new ProductionService.BomRequest(code, productIds.get(productSku), version, true, remark, lines));
        bomIds.put(code, view.id());
    }

    private void seedOpeningStock() {
        LocalDate openingDate = today.minusDays(180);
        String sh = "WH-SH";
        String sz = "WH-SZ";
        open(sh, openingDate, "RM-PCBA01", 550);
        open(sz, openingDate, "RM-PCBA01", 200);
        open(sh, openingDate, "RM-CASE01", 420);
        open(sz, openingDate, "RM-CASE01", 180);
        open(sh, openingDate, "RM-PWR01", 650);
        open(sz, openingDate, "RM-PWR01", 250);
        open(sh, openingDate, "RM-PACK01", 1000);
        open(sz, openingDate, "RM-PACK01", 400);
        open(sh, openingDate, "RM-SENS01", 280);
        open(sz, openingDate, "RM-SENS01", 80);
        open(sh, openingDate, "RM-ANT01", 80);
        open(sz, openingDate, "RM-ANT01", 20);
        open(sh, openingDate, "FG-GW100", 100);
        open(sz, openingDate, "FG-GW100", 85);
        open(sh, openingDate, "FG-SN200", 40);
        open(sz, openingDate, "FG-SN200", 40);
        open(sh, openingDate, "FG-RT300", 10);
        open(sz, openingDate, "FG-RT300", 20);
        open(sh, openingDate, "FG-EDGE500", 60);
        open(sz, openingDate, "FG-EDGE500", 20);
        open(sh, openingDate, "FG-GW200", 60);
        open(sz, openingDate, "FG-GW200", 20);
        open(sh, openingDate, "FG-ACC01", 125);
        open(sz, openingDate, "FG-ACC01", 50);
        BigDecimal inventoryValue = BigDecimal.ZERO;
        for (InventoryService.ProductStockView stock : inventoryService.goodsStockViews()) {
            inventoryValue = inventoryValue.add(stock.stockValue());
        }
        inventoryValue = MoneyUtils.money(inventoryValue);
        BigDecimal bank = new BigDecimal("5000000.00");
        ledgerService.post(openingDate, "OPENING", null, "OPENING", "期初建账：货币资金与存货", List.of(
                ledgerService.debit(Account.BANK, bank, "期初银行存款"),
                ledgerService.debit(Account.INVENTORY, inventoryValue, "期初存货"),
                ledgerService.credit(Account.CAPITAL, bank.add(inventoryValue), "实收资本")));
    }

    private void open(String warehouseCode, LocalDate date, String sku, double qty) {
        ProductService.ProductDto product = findProduct(sku);
        BigDecimal cost = "SERVICE".equals(product.productType()) ? BigDecimal.ZERO : product.standardCost();
        inventoryService.increase(product.id(), warehouseIds.get(warehouseCode), BigDecimal.valueOf(qty), cost, "OPENING",
                "OPENING", null, "OPENING-" + date, "期初库存导入");
    }

    private void seedPurchases() {
        LocalDate d5 = monthDay(5, 8);
        LocalDate d4 = monthDay(4, 12);
        LocalDate d3 = monthDay(3, 10);
        LocalDate d2 = monthDay(2, 8);
        PurchaseOrderService.PurchaseOrderView po1 = buy("S2001", "WH-SH", d5, d5.plusDays(3), "周启明", "主控板首批备货", purchaseLine("RM-PCBA01", 300));
        payPayable(po1.orderNo(), percent(po1.totalAmount(), 0.8), payDay(d5.plusDays(3), 15), "BANK");
        PurchaseOrderService.PurchaseOrderView po2 = buy("S2002", "WH-SH", d4, d4.plusDays(4), "周启明", "外壳组件补库", purchaseLine("RM-CASE01", 300));
        payPayable(po2.orderNo(), po2.totalAmount(), payDay(d4.plusDays(4), 10), "BANK");
        PurchaseOrderService.PurchaseOrderView po3 = buy("S2003", "WH-SH", d3, d3.plusDays(3), "周启明", "电源适配器季度备货", purchaseLine("RM-PWR01", 500));
        payPayable(po3.orderNo(), po3.totalAmount(), payDay(d3.plusDays(3), 12), "BANK");
        PurchaseOrderService.PurchaseOrderView po4 = buy("S2004", "WH-SH", d2, d2.plusDays(4), "周启明", "包装材料补库", purchaseLine("RM-PACK01", 800));
        payPayable(po4.orderNo(), po4.totalAmount(), payDay(d2.plusDays(4), 10), "BANK");
        PurchaseOrderService.PurchaseOrderView po5 = buy("S2005", "WH-SH", today.minusDays(26), today.minusDays(20), "周启明", "传感模组备货", purchaseLine("RM-SENS01", 150));
        // PO5 未付款，账期未到
        PurchaseOrderService.PurchaseOrderView po6 = buy("S2001", "WH-SH", today.minusDays(12), today.minusDays(8), "周启明", "主控板滚动补货", purchaseLine("RM-PCBA01", 200));
        payPayable(po6.orderNo(), new BigDecimal("10000.00"), payDay(today.minusDays(8), 2), "BANK");
        // 已确认待到货
        purchaseOrderService.create(new PurchaseOrderService.PurchaseOrderRequest(partnerIds.get("S2003"), today.minusDays(5), today.plusDays(3),
                warehouseIds.get("WH-SH"), "周启明", "电源适配器安全库存补货", List.of(purchaseLine("RM-PWR01", 400))));
        PurchaseOrderService.PurchaseOrderView confirmed = purchaseOrderService.list("DRAFT", null, null).get(0);
        purchaseOrderService.confirm(confirmed.id());
    }

    private PurchaseOrderService.LineRequest purchaseLine(String sku, double qty) {
        ProductService.ProductDto p = findProduct(sku);
        return new PurchaseOrderService.LineRequest(p.id(), BigDecimal.valueOf(qty), p.purchasePrice(), p.taxRate());
    }

    private PurchaseOrderService.PurchaseOrderView buy(String supplierCode, String warehouseCode, LocalDate orderDate, LocalDate receiveDate,
                                                       String buyer, String remark, PurchaseOrderService.LineRequest... lines) {
        PurchaseOrderService.PurchaseOrderView po = purchaseOrderService.create(new PurchaseOrderService.PurchaseOrderRequest(
                partnerIds.get(supplierCode), orderDate, receiveDate, warehouseIds.get(warehouseCode), buyer, remark, List.of(lines)));
        purchaseOrderService.confirm(po.id());
        return purchaseOrderService.receiveAt(po.id(), receiveDate);
    }

    private void payPayable(String orderNo, BigDecimal amount, LocalDate date, String method) {
        if (amount.signum() <= 0) {
            return;
        }
        FinanceService.PayableView ap = financeService.payables(null, orderNo).stream()
                .filter(p -> orderNo.equals(p.sourceNo())).findFirst().orElseThrow();
        if (amount.compareTo(ap.remainingAmount()) > 0) {
            amount = ap.remainingAmount();
        }
        financeService.pay(ap.id(), amount, date, method, "BANK-" + orderNo, "采购货款支付");
    }

    private void seedProduction() {
        LocalDate cur2 = currentMonthDay(2);
        completeWorkOrder("BOM-GW100", 140, "WH-SH", today.minusDays(160), "首批 GW100 量产");
        completeWorkOrder("BOM-SN200", 60, "WH-SH", today.minusDays(155), "首批 SN200 量产");
        completeWorkOrder("BOM-RT300", 60, "WH-SH", today.minusDays(150), "首批 RT300 量产");
        completeWorkOrder("BOM-RT300", 10, "WH-SH", cur2, "本月 RT300 补产");
        ProductionService.WorkOrderView released = productionService.createWorkOrder(new ProductionService.WorkOrderRequest(
                bomIds.get("BOM-GW100"), BigDecimal.valueOf(40), warehouseIds.get("WH-SH"), today.minusDays(1), today.plusDays(5), "GW100 安全库存补产，已下达待开工"));
        productionService.release(released.id());
        productionService.createWorkOrder(new ProductionService.WorkOrderRequest(
                bomIds.get("BOM-SN200"), BigDecimal.valueOf(20), warehouseIds.get("WH-SH"), today.plusDays(2), today.plusDays(8), "SN200 下周排产计划（草稿）"));
    }

    private void completeWorkOrder(String bomCode, double qty, String warehouseCode, LocalDate completedDate, String remark) {
        ProductionService.WorkOrderView wo = productionService.createWorkOrder(new ProductionService.WorkOrderRequest(
                bomIds.get(bomCode), BigDecimal.valueOf(qty), warehouseIds.get(warehouseCode), completedDate.minusDays(3), completedDate, remark));
        productionService.release(wo.id());
        productionService.completeAt(wo.id(), BigDecimal.valueOf(qty), completedDate);
    }

    private void seedSales() {
        // 第 5 个月前
        var s1 = sell("C1001", monthDay(5, 18), "WH-SH", "苏晚晴", "年度设备联网一期",
                saleLine("FG-GW100", 30), saleLine("FG-SN200", 12), saleLine("FG-RT300", 5), saleLine("SV-CLOUD1", 3));
        payReceivable(s1, s1.totalAmount(), s1, 10, "RECEIPT", "BANK");
        var s2 = sell("C1006", monthDay(5, 22), "WH-SH", "苏晚晴", "产线数据采集试点",
                saleLine("FG-GW200", 15), saleLine("FG-ACC01", 25), saleLine("SV-IMPL01", 2));
        payReceivable(s2, s2.totalAmount(), s2, 8, "RECEIPT", "BANK");
        // 第 4 个月前
        var s3 = sell("C1002", monthDay(4, 16), "WH-SZ", "苏晚晴", "智能装备远程运维",
                saleLine("FG-GW100", 28), saleLine("FG-SN200", 10), saleLine("FG-RT300", 6));
        payReceivable(s3, s3.totalAmount(), s3, 12, "RECEIPT", "BANK");
        var s4 = sell("C1004", monthDay(4, 24), "WH-SH", "苏晚晴", "自动化产线改造配套",
                saleLine("FG-GW100", 20, "479.00"), saleLine("FG-ACC01", 20), saleLine("SV-DEBUG01", 2));
        payReceivable(s4, s4.totalAmount(), s4, 9, "RECEIPT", "BANK");
        // 第 3 个月前
        var s5 = sell("C1003", monthDay(3, 14), "WH-SH", "苏晚晴", "智慧园区物联网平台",
                saleLine("FG-GW100", 40), saleLine("FG-SN200", 15), saleLine("SV-CLOUD1", 4));
        payReceivable(s5, percent(s5.totalAmount(), 0.5), s5, 20, "RECEIPT", "BANK");
        var s6 = sell("C1006", monthDay(3, 26), "WH-SH", "苏晚晴", "华东电子二期扩容",
                saleLine("FG-RT300", 18), saleLine("FG-SN200", 8), saleLine("SV-IMPL01", 2));
        payReceivable(s6, s6.totalAmount(), s6, 15, "RECEIPT", "BANK");
        // 第 2 个月前
        var s7 = sell("C1001", monthDay(2, 12), "WH-SH", "苏晚晴", "星海科技云平台增购",
                saleLine("FG-GW100", 25), saleLine("FG-ACC01", 25), saleLine("SV-CLOUD1", 3));
        payReceivable(s7, s7.totalAmount(), s7, 10, "RECEIPT", "BANK");
        var s8 = sell("C1007", monthDay(2, 20), "WH-SZ", "苏晚晴", "北辰新能源产线监测",
                saleLine("FG-GW100", 15), saleLine("FG-SN200", 12), saleLine("FG-RT300", 3), saleLine("SV-IMPL01", 2));
        payReceivable(s8, percent(s8.totalAmount(), 0.6), s8, 10, "RECEIPT", "WECHAT");
        var s9 = sell("C1005", monthDay(2, 26), "WH-SH", "苏晚晴", "蓝鲸数据机房动环采集",
                saleLine("FG-GW100", 18), saleLine("FG-RT300", 6), saleLine("SV-DEBUG01", 3));
        // 上月
        var s10 = sell("C1001", monthDay(1, 18), "WH-SH", "苏晚晴", "星海科技年度框架续单",
                saleLine("FG-GW100", 30), saleLine("FG-SN200", 12), saleLine("FG-RT300", 4), saleLine("SV-CLOUD1", 4));
        payReceivable(s10, s10.totalAmount(), s10, 8, "RECEIPT", "BANK");
        var s11 = sell("C1004", monthDay(1, 21), "WH-SH", "苏晚晴", "恒泰自动化串口改造项目",
                saleLine("FG-GW100", 18), saleLine("FG-SN200", 8), saleLine("FG-ACC01", 15), saleLine("SV-IMPL01", 1));
        var s12 = sell("C1008", monthDay(1, 25), "WH-SZ", "苏晚晴", "禾木农业温室物联网",
                saleLine("FG-GW100", 10), saleLine("FG-SN200", 4), saleLine("FG-RT300", 2), saleLine("SV-IMPL01", 2));
        payReceivable(s12, percent(s12.totalAmount(), 0.4), s12, 7, "RECEIPT", "ALIPAY");
        var s13 = sell("C1003", monthDay(1, 27), "WH-SH", "苏晚晴", "云帆物联平台扩容",
                saleLine("FG-GW100", 12), saleLine("FG-SN200", 6), saleLine("SV-CLOUD1", 1));
        // 本月
        var s14 = sell("C1002", currentMonthDay(3), "WH-SZ", "苏晚晴", "远景智能 12 月交付批次",
                saleLine("FG-GW100", 20), saleLine("FG-SN200", 8), saleLine("FG-RT300", 3));
        var s15 = sell("C1006", currentMonthDay(6), "WH-SH", "苏晚晴", "华东电子云平台续费与扩容",
                saleLine("FG-GW100", 12), saleLine("FG-SN200", 6), saleLine("SV-IMPL01", 1), saleLine("SV-CLOUD1", 2));
        payReceivable(s15, percent(s15.totalAmount(), 0.5), s15, 1, "RECEIPT", "BANK");
        var s16 = sell("C1004", currentMonthDay(9), "WH-SH", "苏晚晴", "恒泰自动化本月补单",
                saleLine("FG-GW100", 10), saleLine("FG-SN200", 5), saleLine("FG-ACC01", 20), saleLine("SV-DEBUG01", 1));
        var s17 = sell("C1001", currentMonthDay(12), "WH-SH", "苏晚晴", "星海科技云平台增购",
                saleLine("FG-GW100", 15), saleLine("FG-SN200", 6), saleLine("SV-CLOUD1", 2));
        payReceivable(s17, s17.totalAmount(), s17, 2, "RECEIPT", "BANK");
        var s18 = sell("C1007", currentMonthDay(15), "WH-SZ", "苏晚晴", "北辰新能源本月交付",
                saleLine("FG-GW100", 8), saleLine("FG-SN200", 6), saleLine("FG-RT300", 2));
        var s19 = sell("C1005", currentMonthDay(18), "WH-SH", "苏晚晴", "蓝鲸数据本月补货",
                saleLine("FG-GW100", 8), saleLine("FG-SN200", 4), saleLine("SV-DEBUG01", 2));

        // 草稿订单与已确认待发货订单
        salesOrderService.create(new SalesOrderService.SalesOrderRequest(partnerIds.get("C1008"), today, today.plusDays(7),
                warehouseIds.get("WH-SZ"), "苏晚晴", "客户意向订单，待确认交期与折扣", List.of(saleLine("FG-RT300", 4), saleLine("FG-ACC01", 10))));
        salesOrderService.create(new SalesOrderService.SalesOrderRequest(partnerIds.get("C1001"), today, today.plusDays(10),
                warehouseIds.get("WH-SH"), "苏晚晴", "边缘计算盒子新品试用意向，待技术方案确认", List.of(saleLine("FG-EDGE500", 3), saleLine("SV-CLOUD1", 1))));
        SalesOrderService.SalesOrderView confirmed = salesOrderService.list("DRAFT", null, null).get(0);
        SalesOrderService.SalesOrderView pending = salesOrderService.create(new SalesOrderService.SalesOrderRequest(partnerIds.get("C1003"), today,
                today.plusDays(3), warehouseIds.get("WH-SH"), "苏晚晴", "客户已付款定金，等待仓库拣货发运", List.of(saleLine("FG-RT300", 5), saleLine("FG-ACC01", 10))));
        salesOrderService.confirm(pending.id());
    }

    private SalesOrderService.LineRequest saleLine(String sku, double qty) {
        return saleLine(sku, qty, null);
    }

    private SalesOrderService.LineRequest saleLine(String sku, double qty, String price) {
        ProductService.ProductDto p = findProduct(sku);
        BigDecimal unitPrice = price == null ? p.salePrice() : new BigDecimal(price);
        return new SalesOrderService.LineRequest(p.id(), BigDecimal.valueOf(qty), unitPrice, p.taxRate());
    }

    private SalesOrderService.SalesOrderView sell(String customerCode, LocalDate orderDate, String warehouseCode, String salesperson,
                                                  String remark, SalesOrderService.LineRequest... lines) {
        SalesOrderService.SalesOrderView order = salesOrderService.create(new SalesOrderService.SalesOrderRequest(
                partnerIds.get(customerCode), orderDate, orderDate.plusDays(3), warehouseIds.get(warehouseCode), salesperson, remark, List.of(lines)));
        salesOrderService.confirm(order.id());
        LocalDate shipDate = orderDate.plusDays(1);
        if (shipDate.isAfter(today)) {
            shipDate = today;
        }
        return salesOrderService.shipAt(order.id(), shipDate);
    }

    private void payReceivable(SalesOrderService.SalesOrderView order, BigDecimal amount, SalesOrderService.SalesOrderView ignored,
                               int preferDays, String direction, String method) {
        if (amount.signum() <= 0) {
            return;
        }
        FinanceService.ReceivableView ar = financeService.receivables(null, order.orderNo()).stream()
                .filter(r -> order.orderNo().equals(r.sourceNo())).findFirst().orElse(null);
        if (ar == null) {
            return;
        }
        LocalDate date = order.shippedDate().plusDays(preferDays);
        if (date.isAfter(today)) {
            date = today;
        }
        BigDecimal pay = amount.compareTo(ar.remainingAmount()) > 0 ? ar.remainingAmount() : MoneyUtils.money(amount);
        if (pay.signum() > 0) {
            financeService.receive(ar.id(), pay, date, method, "SK-" + order.orderNo(), "销售回款核销");
        }
    }

    private BigDecimal percent(BigDecimal amount, double ratio) {
        return MoneyUtils.money(amount.multiply(BigDecimal.valueOf(ratio)));
    }

    private LocalDate payDay(LocalDate base, int plusDays) {
        LocalDate date = base.plusDays(plusDays);
        return date.isAfter(today) ? today : date;
    }

    private LocalDate monthDay(int monthsAgo, int day) {
        YearMonth ym = YearMonth.now().minusMonths(monthsAgo);
        return ym.atDay(Math.min(day, ym.lengthOfMonth()));
    }

    private LocalDate currentMonthDay(int preferredDay) {
        return today.withDayOfMonth(Math.min(preferredDay, today.getDayOfMonth()));
    }

    /**
     * 将历史演示单据产生的库存流水时间回填为业务发生日期，使库存流水、库龄与补货速度分析更真实。
     */
    private void backfillMovementDates() {
        java.util.Map<String, LocalDate> docDates = new HashMap<>();
        docDates.put("OPENING-" + today.minusDays(180), today.minusDays(180));
        salesOrderRepository.findAll().forEach(o -> {
            if (o.getShippedDate() != null) {
                docDates.put(o.getOrderNo(), o.getShippedDate());
            }
        });
        purchaseOrderRepository.findAll().forEach(o -> {
            if (o.getReceivedDate() != null) {
                docDates.put(o.getOrderNo(), o.getReceivedDate());
            }
        });
        workOrderRepository.findAll().forEach(o -> {
            if (o.getCompletedDate() != null) {
                docDates.put(o.getOrderNo(), o.getCompletedDate());
            }
        });
        List<com.leen.erp.inventory.StockMovement> movements = movementRepository.findAll();
        for (com.leen.erp.inventory.StockMovement movement : movements) {
            LocalDate date = movement.getSourceNo() == null ? null : docDates.get(movement.getSourceNo());
            if (date != null) {
                movement.setOccurredAt(date.atTime(9, 0).plusMinutes(movement.getId() == null ? 0 : movement.getId() % 480));
            }
        }
        movementRepository.saveAll(movements);
    }

    private ProductService.ProductDto findProduct(String sku) {
        return productService.list(sku, null, null, null).stream().filter(p -> p.sku().equals(sku)).findFirst().orElseThrow();
    }
}
