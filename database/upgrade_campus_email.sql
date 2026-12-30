-- Existing accounts start unverified. Never copy the editable contact email.
CREATE TABLE IF NOT EXISTS campus_email_binding (
    user_id BIGINT PRIMARY KEY,
    email VARCHAR(100) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL UNIQUE,
    verified_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES `user`(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
