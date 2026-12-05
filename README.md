# Smart Food Expiration & Inventory Management System (D15)

Aplikasi **Java OOP + Web Server (pure JDK `HttpServer`) + MySQL JDBC** untuk prioritas penjualan (FEFO), diskon dinamis, pemantauan suhu unit penyimpanan, rekomendasi pengadaan ulang, dan perhitungan potensi kerugian makanan.

**Dokumentasi lengkap (OOA, OOD, OOP, pengujian): [LAPORAN_OOP.md](LAPORAN_OOP.md)**

## Prasyarat
- JDK 17 atau lebih baru.
- *(Opsional untuk persistensi database)* XAMPP (MySQL/MariaDB) + driver `mysql-connector-j-*.jar` di folder `lib/`. Tanpa MySQL/driver, aplikasi tetap berjalan normal dengan **In-Memory Fallback**.

## Menjalankan Aplikasi Web
```powershell
.\run-web.bat
```
Atau manual dari folder `SmartFoodInventory`:
```powershell
java -cp "out;lib\*" smartfood.web.SmartFoodWebApp
```
Browser otomatis membuka `http://localhost:8080`.

## Menghubungkan ke Database MySQL (XAMPP / phpMyAdmin)
1. Nyalakan **Apache** & **MySQL** di **XAMPP Control Panel**.
2. *(Opsional — tabel juga dibuat otomatis oleh Java)* Buka `http://localhost/phpmyadmin`, pilih **Import**, lalu impor file [database/smartfood_inventory.sql](database/smartfood_inventory.sql) (atau via terminal XAMPP: `C:\xampp\mysql\bin\mysql.exe -u root < database\smartfood_inventory.sql`).
3. Unduh driver **MySQL Connector/J** (`mysql-connector-j-8.x.x.jar` atau `9.x.x.jar`) lalu letakkan ke folder `SmartFoodInventory\lib\`.
4. Cek pengaturan koneksi di [db.properties](db.properties) (default XAMPP: user `root`, password kosong, database `smartfood_inventory`).
5. Jalankan `.\run-web.bat`. Status koneksi akan tampil di terminal (`Storage : MySQL JDBC (smartfood_inventory)`) dan pada badge di bagian **Inventory Overview**.

## Mode Lain & Automated Tests
```powershell
# Simulasi otomatis di terminal
java -cp "out;lib\*" smartfood.app.Main demo

# Menu interaktif di terminal
java -cp "out;lib\*" smartfood.app.Main

# Automated tests
java -cp out smartfood.test.TestRunner
java -cp out smartfood.test.WebApiTest
```

## Struktur Proyek
```text
SmartFoodInventory/
  database/   Skema SQL MySQL (smartfood_inventory.sql)
  lib/        Tempat file mysql-connector-j-*.jar
  db.properties Konfigurasi koneksi JDBC MySQL
  src/smartfood/
    app/        Entry point CLI & DemoData
    exception/  Hierarki InventoryException
    model/      FoodProduct + 5 subclass, StorageUnit, Supplier, Inventory, record DTO
    service/    InventoryManager (Facade), SalesService, PriorityService, ReorderAdvisor, LossCalculator
    storage/    InventoryRepository, MySqlInventoryRepository (JDBC), InMemoryInventoryRepository, DatabaseConfig
    strategy/   DiscountStrategy + 3 implementasi
    util/       Format mata uang (Money)
    web/        SmartFoodWebApp, SmartFoodWebServer (HttpServer), JsonUtil
    test/       TestRunner & WebApiTest
  web/
    index.html  Antarmuka web organik terhubung ke REST API Java
```
