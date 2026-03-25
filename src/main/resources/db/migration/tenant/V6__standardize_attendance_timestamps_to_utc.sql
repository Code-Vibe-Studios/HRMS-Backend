ALTER TABLE attendance
    MODIFY COLUMN clock_in_time TIMESTAMP(6) NOT NULL,
    MODIFY COLUMN clock_out_time TIMESTAMP(6) NULL;
