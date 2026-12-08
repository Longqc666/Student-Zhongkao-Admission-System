package com.zhongkao.admission.engine;

public record BatchResult(int batch, int admittedCount, int skipCount, int planCount) {
}
