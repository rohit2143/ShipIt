package com.shipit.backend.deployment.entity;

public enum DeploymentTrigger {
    MANUAL,
    WEBHOOK,
    RETRY,
    ROLLBACK
}
