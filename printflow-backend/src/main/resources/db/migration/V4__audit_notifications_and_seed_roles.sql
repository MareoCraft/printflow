-- PrintFlow V4: Audit Logs, Notifications, and Baseline Staff Permissions

CREATE TABLE audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    shop_id BIGINT NULL,
    actor_type VARCHAR(40) NOT NULL,
    actor_id BIGINT NULL,
    action VARCHAR(100) NOT NULL,
    resource_type VARCHAR(80) NOT NULL,
    resource_id VARCHAR(100),
    details_json TEXT,
    ip_address VARCHAR(64),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_audit_logs_shop (shop_id),
    INDEX idx_audit_logs_action (action),
    INDEX idx_audit_logs_created (created_at),
    CONSTRAINT fk_audit_logs_shop FOREIGN KEY (shop_id) REFERENCES shops (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    shop_id BIGINT NULL,
    recipient_type VARCHAR(40) NOT NULL,
    recipient_id BIGINT NULL,
    category VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    reference_type VARCHAR(60),
    reference_id VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_notifications_shop_read (shop_id, is_read),
    CONSTRAINT fk_notifications_shop FOREIGN KEY (shop_id) REFERENCES shops (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Baseline configurable permissions for Shop Staff roles
INSERT INTO shop_permissions (code, name, description) VALUES
    ('VIEW_JOBS', 'View Jobs', 'View incoming and historical print jobs'),
    ('APPROVE_JOBS', 'Approve Jobs', 'Approve pending print requests'),
    ('REJECT_JOBS', 'Reject Jobs', 'Reject pending print requests'),
    ('COLLECT_PAYMENTS', 'Collect Payments', 'Record cash or UPI counter payments'),
    ('MANAGE_QUEUE', 'Manage Print Queue', 'Pause, resume, prioritize, or retry print queue items'),
    ('MONITOR_PRINTERS', 'Monitor Printers', 'View live printer statuses and error states'),
    ('VIEW_REPORTS', 'View Reports', 'View shop revenue and print volume reports');
