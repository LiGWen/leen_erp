package com.leen.erp.finance;

/**
 * 脚手架内置的简化会计科目表。生产环境应将科目表、币种、核算维度做成主数据。
 */
public enum Account {
    BANK("1001", "银行存款", "ASSET", "DEBIT"),
    AR("1122", "应收账款", "ASSET", "DEBIT"),
    INVENTORY("1405", "存货", "ASSET", "DEBIT"),
    AP("2202", "应付账款", "LIABILITY", "CREDIT"),
    TAX("2221", "应交税费", "LIABILITY", "CREDIT"),
    CAPITAL("4001", "实收资本", "EQUITY", "CREDIT"),
    REVENUE("6001", "主营业务收入", "INCOME", "CREDIT"),
    COGS("6401", "主营业务成本", "EXPENSE", "DEBIT"),
    ADJUST("6711", "存货盘盈盘亏", "EXPENSE", "DEBIT");

    private final String code;
    private final String title;
    private final String type;
    private final String normalSide;

    Account(String code, String title, String type, String normalSide) {
        this.code = code;
        this.title = title;
        this.type = type;
        this.normalSide = normalSide;
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public String getType() {
        return type;
    }

    public String getNormalSide() {
        return normalSide;
    }
}
