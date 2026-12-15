-- One row per promised aspect of a listing's honesty report (docs/agent-tasks/07_ai_concierge.md, CON-1), so search
-- can filter "quiet, confirmed by guests" in SQL. It is derived data: HonestyReportService rewrites the rows every time
-- it saves report_json. Whether guests may see them is decided by listing_honesty_reports.status (PUBLISHED only).
CREATE TABLE listing_honesty_aspects (
    room_id       BIGINT      NOT NULL,
    aspect        VARCHAR(30) NOT NULL,
    status        VARCHAR(20) NOT NULL,
    supporting    INT         NOT NULL DEFAULT 0,
    contradicting INT         NOT NULL DEFAULT 0,
    -- CONTRADICTED and not dismissed by an admin
    guest_flag    BOOLEAN     NOT NULL DEFAULT FALSE,
    PRIMARY KEY (room_id, aspect),
    CONSTRAINT fk_honesty_aspects_report FOREIGN KEY (room_id) REFERENCES listing_honesty_reports (room_id) ON DELETE CASCADE,
    CONSTRAINT chk_honesty_aspects_status CHECK (status IN ('CONFIRMED', 'CONTRADICTED', 'DISPUTED', 'NO_DATA'))
);
CREATE INDEX idx_honesty_aspects_aspect_status ON listing_honesty_aspects (aspect, status, room_id);

-- Reports saved before this migration.
INSERT IGNORE INTO listing_honesty_aspects (room_id, aspect, status, supporting, contradicting, guest_flag)
SELECT r.room_id, claim.aspect, claim.status, COALESCE(claim.supporting, 0), COALESCE(claim.contradicting, 0),
       COALESCE(claim.visible, 'false') IN ('true', '1')
FROM listing_honesty_reports r
JOIN JSON_TABLE(IF(JSON_VALID(r.report_json), r.report_json, '{}'), '$.claims[*]' COLUMNS (
    aspect        VARCHAR(30) PATH '$.aspect',
    status        VARCHAR(20) PATH '$.status',
    supporting    INT         PATH '$.supporting',
    contradicting INT         PATH '$.contradicting',
    visible       VARCHAR(5)  PATH '$.visibleToGuests'
)) AS claim
WHERE claim.aspect IS NOT NULL AND claim.status IN ('CONFIRMED', 'CONTRADICTED', 'DISPUTED', 'NO_DATA');
