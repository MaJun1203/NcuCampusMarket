-- MySQL 8. Back up the database and pause writes. Run the checks first.
-- If either query returns rows, resolve the listed accounts before continuing.
SELECT GROUP_CONCAT(id ORDER BY id) AS conflicting_user_ids, COUNT(*) AS accounts
FROM `user`
WHERE NULLIF(TRIM(phone), '') IS NOT NULL
GROUP BY TRIM(phone) HAVING COUNT(*) > 1;

SELECT GROUP_CONCAT(id ORDER BY id) AS conflicting_user_ids, COUNT(*) AS accounts
FROM `user`
WHERE NULLIF(TRIM(email), '') IS NOT NULL
GROUP BY LOWER(CONVERT(TRIM(email) USING utf8mb4)) COLLATE utf8mb4_unicode_ci HAVING COUNT(*) > 1;

-- Only run once both checks are empty. Missing contact values remain optional.
UPDATE `user` SET phone = NULLIF(TRIM(phone), ''),
                  email = NULLIF(LOWER(TRIM(email)), ''),
                  update_time = update_time;
ALTER TABLE `user`
    MODIFY email VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL,
    ADD UNIQUE KEY uq_user_phone (phone),
    ADD UNIQUE KEY uq_user_email (email);
