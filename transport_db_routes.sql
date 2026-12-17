-- Routes and trip (delivery memo) enhancements for transport_db
-- Re-runnable: every step checks information_schema first, so it is safe to run
-- whether or not Hibernate (ddl-auto=update) has already created these objects.
-- Run with: mysql -u <user> -p < transport_db_routes.sql

USE transport_db;

-- 1. Routes master
CREATE TABLE IF NOT EXISTS `routes` (
  `route_id` bigint NOT NULL AUTO_INCREMENT,
  `origin` varchar(100) NOT NULL,
  `destination` varchar(100) NOT NULL,
  `distance_km` decimal(10,2) DEFAULT NULL,
  `active` bit(1) NOT NULL DEFAULT b'1',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`route_id`),
  UNIQUE KEY `uk_routes_origin_destination` (`origin`,`destination`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 2. Trip fields on delivery_memos (memo = trip)
DROP PROCEDURE IF EXISTS add_trip_columns;
DELIMITER $$
CREATE PROCEDURE add_trip_columns()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'delivery_memos' AND COLUMN_NAME = 'route_id') THEN
    ALTER TABLE `delivery_memos` ADD COLUMN `route_id` bigint DEFAULT NULL;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'delivery_memos' AND COLUMN_NAME = 'status') THEN
    ALTER TABLE `delivery_memos` ADD COLUMN `status` varchar(20) NOT NULL DEFAULT 'PLANNED';
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'delivery_memos' AND COLUMN_NAME = 'departure_date') THEN
    ALTER TABLE `delivery_memos` ADD COLUMN `departure_date` date DEFAULT NULL;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'delivery_memos' AND COLUMN_NAME = 'arrival_date') THEN
    ALTER TABLE `delivery_memos` ADD COLUMN `arrival_date` date DEFAULT NULL;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'delivery_memos' AND INDEX_NAME = 'idx_delivery_memos_route_id') THEN
    ALTER TABLE `delivery_memos` ADD KEY `idx_delivery_memos_route_id` (`route_id`);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'delivery_memos' AND INDEX_NAME = 'idx_delivery_memos_status') THEN
    ALTER TABLE `delivery_memos` ADD KEY `idx_delivery_memos_status` (`status`);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'delivery_memos'
                   AND CONSTRAINT_NAME = 'fk_delivery_memos_route' AND CONSTRAINT_TYPE = 'FOREIGN KEY') THEN
    ALTER TABLE `delivery_memos`
      ADD CONSTRAINT `fk_delivery_memos_route` FOREIGN KEY (`route_id`) REFERENCES `routes` (`route_id`);
  END IF;
END$$
DELIMITER ;

CALL add_trip_columns();
DROP PROCEDURE add_trip_columns;
