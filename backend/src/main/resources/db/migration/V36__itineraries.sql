-- Route through Armenia in one booking (docs/agent-tasks/06_route_one_booking.md, RTE-1).
-- An itinerary is a chain of stays at different listings, held and paid as one unit:
-- after the saga ends either every leg is CONFIRMED or none is (and the money is returned).

CREATE TABLE itineraries (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    guest_id          BIGINT         NOT NULL,
    status            VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    adults            INT            NOT NULL,
    children          INT            NOT NULL DEFAULT 0,
    total_price       DECIMAL(10, 2) NULL,
    -- one PaymentIntent for the whole route
    payment_intent_id VARCHAR(100)   NULL,
    hold_expires_at   DATETIME       NULL,
    failure_reason    VARCHAR(500)   NULL,
    created_at        DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME       NULL,
    CONSTRAINT uk_itineraries_payment_intent UNIQUE (payment_intent_id),
    CONSTRAINT fk_itineraries_guest FOREIGN KEY (guest_id) REFERENCES users (id),
    CONSTRAINT chk_itineraries_status CHECK (status IN
        ('DRAFT', 'HOLDING', 'PAYING', 'CONFIRMED', 'FAILED', 'COMPENSATED', 'CANCELLED')),
    CONSTRAINT chk_itineraries_guests CHECK (adults >= 1 AND children >= 0)
);
CREATE INDEX idx_itineraries_guest ON itineraries (guest_id, created_at);
CREATE INDEX idx_itineraries_status ON itineraries (status, hold_expires_at);

-- Legs in travel order (seq 1..n). check_out of leg i equals check_in of leg i+1 (checked in the service).
CREATE TABLE itinerary_legs (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    itinerary_id BIGINT         NOT NULL,
    seq          INT            NOT NULL,
    place        VARCHAR(100)   NOT NULL,
    room_id      BIGINT         NOT NULL,
    check_in     DATE           NOT NULL,
    check_out    DATE           NOT NULL,
    price_total  DECIMAL(10, 2) NOT NULL,
    booking_id   BIGINT         NULL,
    status       VARCHAR(20)    NOT NULL DEFAULT 'PLANNED',
    CONSTRAINT uk_itinerary_legs_seq UNIQUE (itinerary_id, seq),
    CONSTRAINT fk_itinerary_legs_itinerary FOREIGN KEY (itinerary_id) REFERENCES itineraries (id) ON DELETE CASCADE,
    CONSTRAINT fk_itinerary_legs_room FOREIGN KEY (room_id) REFERENCES rooms (id),
    CONSTRAINT fk_itinerary_legs_booking FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE SET NULL,
    CONSTRAINT chk_itinerary_legs_status CHECK (status IN ('PLANNED', 'HELD', 'CONFIRMED', 'RELEASED', 'CANCELLED')),
    CONSTRAINT chk_itinerary_legs_dates CHECK (check_out > check_in),
    CONSTRAINT chk_itinerary_legs_seq CHECK (seq >= 1)
);

-- A booking that is one leg of a route. The ordinary 15-minute expiry job skips these holds:
-- routes have their own expiry that releases all legs together.
ALTER TABLE bookings
    ADD COLUMN itinerary_id BIGINT NULL,
    ADD CONSTRAINT fk_bookings_itinerary FOREIGN KEY (itinerary_id) REFERENCES itineraries (id) ON DELETE SET NULL;
CREATE INDEX idx_bookings_itinerary ON bookings (itinerary_id);

-- Saga journal (RTE-4): every step written before and after it runs, so a restart can finish or compensate
-- a saga that stopped half way.
CREATE TABLE itinerary_saga_steps (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    itinerary_id BIGINT       NOT NULL,
    step         VARCHAR(30)  NOT NULL,
    leg_seq      INT          NULL,
    outcome      VARCHAR(20)  NOT NULL,
    detail       VARCHAR(500) NULL,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_itinerary_saga_steps_itinerary FOREIGN KEY (itinerary_id) REFERENCES itineraries (id) ON DELETE CASCADE,
    CONSTRAINT chk_itinerary_saga_steps_outcome CHECK (outcome IN ('STARTED', 'DONE', 'FAILED', 'COMPENSATED'))
);
CREATE INDEX idx_itinerary_saga_steps_itinerary ON itinerary_saga_steps (itinerary_id, id);
