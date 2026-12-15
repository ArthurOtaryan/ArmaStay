CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    first_name VARCHAR(255) NOT NULL,
    last_name VARCHAR(255) NOT NULL,
    country_code VARCHAR(255) NOT NULL,
    phone_number VARCHAR(255) NOT NULL,
    full_phone_number VARCHAR(255),
    password VARCHAR(255) NOT NULL,
    role VARCHAR(255),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS rooms (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_type VARCHAR(255),
    room_price DECIMAL(19, 2),
    room_photo_url VARCHAR(255),
    room_description VARCHAR(255),
    address VARCHAR(255),
    city VARCHAR(255),
    latitude DOUBLE,
    longitude DOUBLE,
    max_adults INT NOT NULL,
    max_children INT NOT NULL,
    max_capacity INT NOT NULL,
    hotel_name VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS bookings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    check_in_date DATE NOT NULL,
    check_out_date DATE,
    num_of_adults INT NOT NULL,
    num_of_children INT NOT NULL,
    total_num_of_guest INT NOT NULL,
    booking_confirmation_code VARCHAR(255),
    total_price DECIMAL(19, 2),
    discount DECIMAL(19, 2),
    user_id BIGINT NOT NULL,
    room_id BIGINT NOT NULL,
    CONSTRAINT fk_bookings_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_bookings_room FOREIGN KEY (room_id) REFERENCES rooms (id)
);

CREATE TABLE IF NOT EXISTS reviews (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rating INT NOT NULL,
    comment VARCHAR(1000),
    created_at DATETIME(6),
    user_id BIGINT NOT NULL,
    room_id BIGINT NOT NULL,
    CONSTRAINT fk_reviews_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_reviews_room FOREIGN KEY (room_id) REFERENCES rooms (id)
);
