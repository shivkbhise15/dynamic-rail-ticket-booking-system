-- Inventory is for a physical seat on a particular service date, not for every date.
ALTER TABLE seat_reservation ADD COLUMN journey_date DATE;
UPDATE seat_reservation sr
SET journey_date = b.journey_date
FROM booking b
WHERE b.id = sr.booking_id;
ALTER TABLE seat_reservation ALTER COLUMN journey_date SET NOT NULL;

ALTER TABLE seat_reservation DROP CONSTRAINT ex_seat_reservation_no_overlap;
ALTER TABLE seat_reservation ADD CONSTRAINT ex_seat_reservation_no_overlap
    EXCLUDE USING gist (
        seat_id WITH =,
        journey_date WITH =,
        int4range(from_stop_order, to_stop_order, '[)') WITH &&
    ) WHERE (state IN ('HELD','CONFIRMED'));
CREATE INDEX ix_reservation_date_segment ON seat_reservation(journey_date, from_stop_order, to_stop_order);

INSERT INTO station (id, code, name, city) VALUES
('00000000-0000-0000-0000-000000000001','HYB','Hyderabad Deccan','Hyderabad'),
('00000000-0000-0000-0000-000000000002','BZA','Vijayawada Junction','Vijayawada'),
('00000000-0000-0000-0000-000000000003','NLR','Nellore','Nellore'),
('00000000-0000-0000-0000-000000000004','MAS','Chennai Central','Chennai'),
('00000000-0000-0000-0000-000000000005','GNT','Guntur Junction','Guntur');

INSERT INTO train (id, train_number, name) VALUES
('10000000-0000-0000-0000-000000000001','RS101','Coastal Dayliner (simulated)'),
('10000000-0000-0000-0000-000000000002','RS202','Deccan Connector (simulated)');

INSERT INTO train_stop (id, train_id, station_id, stop_order, arrival_time, departure_time, day_offset) VALUES
('20000000-0000-0000-0000-000000000001','10000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001',0,NULL,'18:00',0),
('20000000-0000-0000-0000-000000000002','10000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000002',1,'23:00','23:10',0),
('20000000-0000-0000-0000-000000000003','10000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000003',2,'02:30','02:35',1),
('20000000-0000-0000-0000-000000000004','10000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000004',3,'07:00',NULL,1),
('20000000-0000-0000-0000-000000000005','10000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000001',0,NULL,'06:00',0),
('20000000-0000-0000-0000-000000000006','10000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000005',1,'10:00','10:10',0),
('20000000-0000-0000-0000-000000000007','10000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000004',2,'18:00',NULL,0);

INSERT INTO coach (id, train_id, coach_code, travel_class, coach_order) VALUES
('30000000-0000-0000-0000-000000000001','10000000-0000-0000-0000-000000000001','S1','SLEEPER',0),
('30000000-0000-0000-0000-000000000002','10000000-0000-0000-0000-000000000001','B1','AC_3',1),
('30000000-0000-0000-0000-000000000003','10000000-0000-0000-0000-000000000002','CC1','CHAIR_CAR',0);

-- Four sleeper bays: six berths in the main bay and two side berths per bay.
INSERT INTO seat (id, coach_id, seat_number, berth_type, layout_row, layout_column)
SELECT gen_random_uuid(), c.id, n::text,
       CASE ((n - 1) % 8)
           WHEN 0 THEN 'LOWER' WHEN 1 THEN 'MIDDLE' WHEN 2 THEN 'UPPER'
           WHEN 3 THEN 'LOWER' WHEN 4 THEN 'MIDDLE' WHEN 5 THEN 'UPPER'
           WHEN 6 THEN 'SIDE_LOWER' ELSE 'SIDE_UPPER'
       END,
       ((n - 1) / 8) * 2 + CASE WHEN ((n - 1) % 8) IN (3,4,5,7) THEN 1 ELSE 0 END,
       CASE ((n - 1) % 8)
           WHEN 0 THEN 0 WHEN 1 THEN 1 WHEN 2 THEN 2 WHEN 3 THEN 0
           WHEN 4 THEN 1 WHEN 5 THEN 2 WHEN 6 THEN 3 ELSE 3
       END
FROM coach c CROSS JOIN generate_series(1,32) n
WHERE c.coach_code IN ('S1','B1');

INSERT INTO seat (id, coach_id, seat_number, berth_type, layout_row, layout_column)
SELECT gen_random_uuid(), c.id, n::text, 'SEAT', (n - 1) / 4, (n - 1) % 4
FROM coach c CROSS JOIN generate_series(1,32) n
WHERE c.coach_code = 'CC1';
