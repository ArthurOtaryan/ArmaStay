package com.armastay.entity;

/** Result of one saga journal step (RTE-4). */
public enum SagaStepOutcome {
    STARTED, DONE, FAILED, COMPENSATED
}
