package com.zhongkao.admission.engine;

public final class PlanBalance {
    private final long planId;
    private final int initialQuota;
    private int transferIn;
    private int transferOut;
    private int admitted;
    private int remain;

    public PlanBalance(long planId, int initialQuota) {
        if (initialQuota < 0) {
            throw new IllegalArgumentException("初始名额不能为负");
        }
        this.planId = planId;
        this.initialQuota = initialQuota;
        this.remain = initialQuota;
    }

    public PlanBalance(long planId, int initialQuota, int transferIn, int transferOut, int admitted, int remain) {
        this.planId = planId;
        this.initialQuota = initialQuota;
        this.transferIn = transferIn;
        this.transferOut = transferOut;
        this.admitted = admitted;
        this.remain = remain;
        verify();
    }

    public long planId() {
        return planId;
    }

    public int initialQuota() {
        return initialQuota;
    }

    public int transferIn() {
        return transferIn;
    }

    public int transferOut() {
        return transferOut;
    }

    public int admitted() {
        return admitted;
    }

    public int remain() {
        return remain;
    }

    public void admitOne() {
        if (remain <= 0) {
            throw new IllegalStateException("计划余额不足: " + planId);
        }
        admitted++;
        remain--;
    }

    public void transferOut(int qty) {
        if (qty <= 0) {
            throw new IllegalArgumentException("结转数量必须大于 0");
        }
        if (qty > remain) {
            throw new IllegalStateException("结转数量超过余额: plan=" + planId + ", qty=" + qty + ", remain=" + remain);
        }
        transferOut += qty;
        remain -= qty;
    }

    public void transferIn(int qty) {
        if (qty <= 0) {
            throw new IllegalArgumentException("转入数量必须大于 0");
        }
        transferIn += qty;
        remain += qty;
    }

    public boolean balanced() {
        return initialQuota + transferIn - transferOut == admitted + remain;
    }

    public void verify() {
        if (initialQuota < 0 || transferIn < 0 || transferOut < 0 || admitted < 0 || remain < 0) {
            throw new IllegalStateException("余额列不能为负: plan=" + planId);
        }
        if (!balanced()) {
            throw new IllegalStateException("余额等式不成立: plan=" + planId);
        }
    }
}
