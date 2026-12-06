-- =============================================================================
-- Smart Food Expiration & Inventory Management System (D15)
-- Skema Database MySQL / MariaDB (XAMPP / phpMyAdmin)
-- =============================================================================

CREATE DATABASE IF NOT EXISTS smartfood_inventory
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE smartfood_inventory;

-- 1. Unit penyimpanan fisik (Composition di Inventory)
CREATE TABLE IF NOT EXISTS storage_units (
    id VARCHAR(32) PRIMARY KEY,
    condition_type ENUM('AMBIENT', 'CHILLED', 'FROZEN') NOT NULL,
    current_temperature DOUBLE NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Pemasok produk (Aggregation di Inventory)
CREATE TABLE IF NOT EXISTS suppliers (
    name VARCHAR(120) PRIMARY KEY,
    lead_time_days INT NOT NULL CHECK (lead_time_days >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Batch produk makanan (Inheritance: Dairy/Meat/Bakery/Frozen/DryGoods)
CREATE TABLE IF NOT EXISTS food_batches (
    batch_code VARCHAR(32) PRIMARY KEY,
    sku VARCHAR(32) NOT NULL,
    name VARCHAR(150) NOT NULL,
    subclass_type ENUM('DairyProduct', 'MeatProduct', 'BakeryProduct', 'FrozenProduct', 'DryGoodsProduct') NOT NULL,
    special_flag TINYINT(1) NOT NULL DEFAULT 0,
    quantity INT NOT NULL CHECK (quantity >= 0),
    unit_cost DOUBLE NOT NULL CHECK (unit_cost > 0),
    base_price DOUBLE NOT NULL,
    expiry_date DATE NOT NULL,
    min_stock INT NOT NULL DEFAULT 0 CHECK (min_stock >= 0),
    supplier_name VARCHAR(120) NOT NULL,
    storage_unit_id VARCHAR(32) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_food_batches_sku (sku),
    CONSTRAINT fk_batch_supplier
        FOREIGN KEY (supplier_name) REFERENCES suppliers(name)
        ON UPDATE CASCADE,
    CONSTRAINT fk_batch_storage_unit
        FOREIGN KEY (storage_unit_id) REFERENCES storage_units(id)
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Header struk penjualan FEFO
CREATE TABLE IF NOT EXISTS sale_receipts (
    receipt_no VARCHAR(32) PRIMARY KEY,
    sale_date DATE NOT NULL,
    total_amount DOUBLE NOT NULL,
    total_discount DOUBLE NOT NULL,
    total_quantity INT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Detail baris struk per batch
CREATE TABLE IF NOT EXISTS sale_receipt_lines (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    receipt_no VARCHAR(32) NOT NULL,
    batch_code VARCHAR(32) NOT NULL,
    sku VARCHAR(32) NOT NULL,
    product_name VARCHAR(150) NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    base_price DOUBLE NOT NULL,
    final_price DOUBLE NOT NULL,
    discount_rate DOUBLE NOT NULL,
    CONSTRAINT fk_line_receipt
        FOREIGN KEY (receipt_no) REFERENCES sale_receipts(receipt_no)
        ON DELETE CASCADE,
    CONSTRAINT fk_line_batch
        FOREIGN KEY (batch_code) REFERENCES food_batches(batch_code)
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Riwayat penjualan harian per SKU (untuk DemandEstimator 14 hari)
CREATE TABLE IF NOT EXISTS sales_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku VARCHAR(32) NOT NULL,
    sale_date DATE NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    INDEX idx_sales_history_sku_date (sku, sale_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Log pembuangan stok kedaluwarsa (LossRecord)
CREATE TABLE IF NOT EXISTS disposal_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_code VARCHAR(32) NOT NULL,
    product_name VARCHAR(150) NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    loss_value DOUBLE NOT NULL,
    disposal_date DATE NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Status aplikasi & simulasi (tanggal sistem, strategi diskon aktif, counter)
CREATE TABLE IF NOT EXISTS app_state (
    config_key VARCHAR(64) PRIMARY KEY,
    config_value VARCHAR(255) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
