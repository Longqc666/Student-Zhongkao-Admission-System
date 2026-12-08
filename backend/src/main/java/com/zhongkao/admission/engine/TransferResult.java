package com.zhongkao.admission.engine;

public record TransferResult(int sourceBatch, int transferredSources, int totalQty, int skippedExisting) {
}
