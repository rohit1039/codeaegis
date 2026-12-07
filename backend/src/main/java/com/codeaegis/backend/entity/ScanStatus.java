package com.codeaegis.backend.entity;

public enum ScanStatus {
    QUEUED,
    PREPARING_REPOSITORY,
    CLONING_REPOSITORY,
    RUNNING_TRIVY,
    PARSING_REPORT,
    SAVING_RESULTS,
    COMPLETED,
    FAILED
}