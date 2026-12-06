# Smart Food Expiration and Inventory Management System (D15)

Aplikasi pengelolaan persediaan makanan berbasis **Java (OOP)** yang menentukan prioritas penjualan (FEFO + skor risiko), menghitung diskon dinamis, merekomendasikan pengadaan ulang, dan menghitung potensi kerugian akibat produk kedaluwarsa.

---

# BAGIAN 1 — OBJECT-ORIENTED ANALYSIS (OOA)

## 1.1 Latar Belakang dan Masalah
Toko/swalayan makanan menyimpan produk dengan masa simpan dan syarat suhu berbeda-beda. Pencatatan manual menyebabkan: (1) barang dijual tidak berurutan sehingga ada yang kedaluwarsa, (2) diskon diberikan asal-asalan, (3) pemesanan ulang terlambat atau berlebihan, (4) kerugian baru diketahui setelah barang dibuang.

## 1.2 Tujuan Sistem
1. Mencatat stok per **batch** (jumlah, jenis, kondisi penyimpanan, tanggal kedaluwarsa).
2. Menentukan **prioritas penjualan** secara objektif.
3. Menghitung **diskon dinamis** yang makin besar mendekati kedaluwarsa, dengan batas rugi.
4. Memberi **rekomendasi pengadaan ulang** berbasis permintaan, lead time, dan umur simpan.
5. Menghitung **potensi kerugian** (sudah kedaluwarsa + diproyeksikan tidak laku) beserta estimasi penghematan jika diskon diterapkan.

## 1.3 Aktor
| Aktor | Peran |
|---|---|
| Staf Gudang | Menambah batch, memantau suhu unit penyimpanan, membuang barang kedaluwarsa |
| Kasir | Menjual produk (FEFO) dengan harga diskon otomatis |
| Manajer Toko | Melihat dashboard, rekomendasi pengadaan, laporan kerugian, mengganti strategi diskon |
| Waktu Sistem (aktor sekunder) | Hari berjalan; dapat dimajukan untuk simulasi |

## 1.4 Kebutuhan Fungsional
| ID | Kebutuhan |
|---|---|
| FR-01 | Sistem mengelola batch produk dengan 5 kategori: Dairy, Meat, Bakery, Frozen, DryGoods |
| FR-02 | Sistem menghitung umur efektif = sisa hari hingga kedaluwarsa − penalti suhu penyimpanan |
| FR-03 | Sistem menentukan status: Segar, Mendekati Kedaluwarsa, Kritis, Kedaluwarsa |
| FR-04 | Sistem menghasilkan daftar prioritas penjualan (skor dan FEFO) |
| FR-05 | Sistem menghitung diskon dinamis per batch; strategi diskon dapat diganti |
| FR-06 | Sistem memproses penjualan FEFO lintas batch dan mencetak struk |
| FR-07 | Sistem menolak penjualan stok kurang / batch kedaluwarsa |
| FR-08 | Sistem merekomendasikan pengadaan ulang (jumlah, pemasok, urgensi) |
| FR-09 | Sistem menghitung potensi kerugian dan estimasi penghematan |
| FR-10 | Sistem memberi peringatan suhu abnormal dan batch kritis/kedaluwarsa |
| FR-11 | Sistem mensimulasikan perjalanan waktu dan mencatat pembuangan stok |

**Non-fungsional:** kode modular (package terpisah), mudah dikembangkan (kategori/strategi baru tanpa mengubah kode lama), validasi input kuat, dapat diuji otomatis.

## 1.5 Use Case
```mermaid
flowchart LR
    G([Staf Gudang]) --> UC1(Tambah batch)
    G --> UC2(Ubah suhu unit penyimpanan)
    G --> UC3(Buang stok kedaluwarsa)
    K([Kasir]) --> UC4(Jual produk FEFO)
    K --> UC5(Lihat harga diskon)
    M([Manajer]) --> UC6(Lihat dashboard dan peringatan)
    M --> UC7(Lihat prioritas penjualan)
    M --> UC8(Rekomendasi pengadaan)
    M --> UC9(Laporan potensi kerugian)
    M --> UC10(Ganti strategi diskon)
    M --> UC11(Majukan tanggal simulasi)
```

### Deskripsi Use Case Utama
**UC4 – Jual produk FEFO**
- Pra-kondisi: SKU terdaftar. Pemicu: kasir memasukkan SKU dan jumlah.
- Alur normal: sistem mengumpulkan batch layak jual → mengurutkan berdasarkan umur efektif terpendek → mengambil stok batch demi batch → menghitung harga diskon tiap batch → mencatat riwayat penjualan → mencetak struk.
- Alternatif: stok layak jual < jumlah → `InsufficientStockException` (stok tidak berubah). Batch tertentu kedaluwarsa → `ExpiredProductException`.

**UC8 – Rekomendasi pengadaan**
- Sistem mengestimasi permintaan harian → memproyeksikan unit yang sempat laku sebelum kedaluwarsa → bila ≤ titik pesan, hitung jumlah pesan dan urgensi.

**UC9 – Laporan kerugian**
- Sistem memproyeksikan sell-through tiap batch (FEFO) → unit kedaluwarsa dan unit tak laku menjadi kerugian → hitung rugi penuh vs rugi bila dijual pada harga salvage.

## 1.6 Aturan Bisnis (Business Rules)
| Kode | Aturan |
|---|---|
| BR-01 | Penalti suhu (hari) = ⌈ simpangan suhu dari rentang ideal × sensitivitas kategori ⌉ |
| BR-02 | Umur efektif = hari ke kedaluwarsa − penalti. Efektif ≤ 0 → **Kedaluwarsa** (tidak boleh dijual). ≤ ambang kritis → **Kritis**. ≤ ambang mendekati → **Mendekati**. Selain itu **Segar** |
| BR-03 | Skor prioritas = `100/(efektif+1) × bobotMudahRusak × (1 + min(qty,100)/200)`. Level: ≥40 Tinggi, ≥15 Sedang, selain itu Rendah |
| BR-04 | Penjualan wajib **FEFO** (umur efektif terpendek dulu) |
| BR-05 | Diskon = `maksDiskonKategori × (0.3 + 0.7 × rasio)`, rasio = `1 − efektif/(ambangMendekati+1)`; Segar dan Kedaluwarsa = 0% |
| BR-06 | Harga akhir dibulatkan Rp100, ≤ harga dasar, dan **≥ 60% harga pokok** |
| BR-07 | Permintaan harian = total jual 14 hari terakhir / 14; tanpa riwayat → `stokMinimum/5` |
| BR-08 | Titik pesan = `d × (leadTime + 2)`; jumlah pesan = `⌈d × (leadTime + hariCakupan)⌉ − stokTerpakai`; hariCakupan = `min(7, max(1, umurRakKhas − leadTime))` |
| BR-09 | Urgensi TINGGI bila stokTerpakai ≤ `d × leadTime` (stok habis sebelum barang tiba) |
| BR-10 | Proyeksi sell-through batch k = `min(qty, ⌊d × efektif_k − teralokasiBatchSebelumnya⌋)` |
| BR-11 | Kerugian = kedaluwarsa (qty × pokok) + berisiko (qty tak laku × pokok). Mitigasi: rugi/unit = max(0, pokok − hargaSalvage) |

## 1.7 Identifikasi Kelas (Analisis Kata Benda) dan CRC Singkat
Kandidat dari kata benda: produk, batch, kategori, stok, suhu, penyimpanan, kedaluwarsa, pemasok, penjualan, struk, diskon, prioritas, rekomendasi, kerugian, riwayat penjualan.

| Kelas | Tanggung jawab | Kolaborator |
|---|---|---|
| `FoodProduct` (abstrak) | Menyimpan data batch, menghitung umur efektif dan status | `StorageUnit`, `Supplier` |
| `DairyProduct`, `MeatProduct`, `BakeryProduct`, `FrozenProduct`, `DryGoodsProduct` | Mendefinisikan aturan kategori | `FoodProduct` |
| `StorageUnit`, `StorageCondition` | Suhu aktual dan rentang suhu ideal | – |
| `Supplier` | Lead time pemasok | – |
| `Inventory` | Menampung batch, unit, pemasok, riwayat | `FoodProduct`, `StorageUnit` |
| `PriorityService` | Skor dan antrean prioritas | `FoodProduct` |
| `DiscountStrategy` + implementasi, `DiscountCalculator` | Tarif dan harga akhir | `FoodProduct` |
| `DemandEstimator`, `SellThroughProjector` | Estimasi permintaan dan proyeksi laku | `SalesHistory` |
| `ReorderAdvisor`, `LossCalculator` | Rekomendasi dan kerugian | `Inventory`, estimator, projector |
| `SalesService` | Proses jual FEFO | `Inventory`, `DiscountCalculator` |
| `InventoryManager` | Facade seluruh fitur | semua service |

## 1.8 Asumsi
1. Satu objek `FoodProduct` = satu **batch** (lot) dengan satu tanggal kedaluwarsa.
2. Mata uang Rupiah; hari dihitung per tanggal kalender; "hari-H kedaluwarsa" dianggap tidak layak jual.
3. Penyimpangan suhu mengurangi umur simpan secara linear sesuai sensitivitas kategori.
4. Data disimpan di memori (tanpa database) untuk fokus pada logika OOP; persistensi masuk pengembangan lanjutan.

---

# BAGIAN 2 — OBJECT-ORIENTED DESIGN (OOD)

## 2.1 Arsitektur Package
```
smartfood
 ├── model       Entitas domain: FoodProduct + 5 subclass, StorageUnit, Supplier, Inventory, record DTO
 ├── strategy    DiscountStrategy + 3 implementasi
 ├── service     Logika bisnis: Priority, Discount, Demand, Projector, Reorder, Loss, Sales, InventoryManager
 ├── exception   Hierarki exception bisnis
 ├── util        Money (format Rupiah)
 ├── app         Main (menu), DemoData, ReportPrinter
 └── test        TestRunner (17 skenario)
```
Arsitektur berlapis: **UI (app) → Facade (InventoryManager) → Service → Model**.

## 2.2 Class Diagram
```mermaid
classDiagram
    class Reportable {
        <<interface>>
        +toReportLine(today) String
    }
    class FoodProduct {
        <<abstract>>
        -String batchCode
        -String sku
        -String name
        -int quantity
        -double unitCost
        -double basePrice
        -LocalDate expiryDate
        -int minStock
        +effectiveDaysLeft(today) long
        +getStatus(today) FreshnessStatus
        +isSellable(today) boolean
        +reduceStock(amount)
        +getCategory()* String
        +getRequiredCondition()* StorageCondition
        +getTemperatureSensitivity()* double
        +getCriticalThresholdDays()* int
        +getNearExpiryThresholdDays()* int
        +getPerishabilityWeight()* double
        +getMaxDiscountRate()* double
        +getTypicalShelfLifeDays()* int
    }
    class DairyProduct { -boolean uht }
    class MeatProduct { -boolean raw }
    class BakeryProduct { -boolean withPreservative }
    class FrozenProduct
    class DryGoodsProduct
    class StorageUnit {
        -String id
        -double currentTemperature
        +setCurrentTemperature(t)
    }
    class StorageCondition {
        <<enumeration>>
        AMBIENT
        CHILLED
        FROZEN
        +deviation(t) double
    }
    class Supplier {
        -String name
        -int leadTimeDays
    }
    class Inventory {
        -Map batches
        -Map storageUnits
        -SalesHistory salesHistory
        +addBatch(p)
        +batchesBySku(sku) List
    }
    class DiscountStrategy {
        <<interface>>
        +discountRate(product, today) double
    }
    class DynamicDiscountStrategy
    class AggressiveDiscountStrategy
    class NoDiscountStrategy
    class DiscountCalculator {
        -DiscountStrategy strategy
        +finalPrice(p, today) double
        +salvagePrice(p) double
    }
    class PriorityService {
        +priorityScore(p, today) double
        +buildQueue(products, today) PriorityQueue
    }
    class SalesService {
        +sellBySku(sku, qty, today) SaleReceipt
        +sellBatch(code, qty, today) SaleReceipt
    }
    class ReorderAdvisor {
        +recommend(today) List
    }
    class LossCalculator {
        +calculate(today) LossReport
    }
    class InventoryManager {
        -LocalDate today
        +sell() +sellingPriority() +reorderRecommendations() +lossReport() +disposeExpired() +advanceDays()
    }

    Reportable <|.. FoodProduct
    FoodProduct <|-- DairyProduct
    FoodProduct <|-- MeatProduct
    FoodProduct <|-- BakeryProduct
    FoodProduct <|-- FrozenProduct
    FoodProduct <|-- DryGoodsProduct
    FoodProduct --> StorageUnit : disimpan di
    FoodProduct --> Supplier : dipasok oleh
    StorageUnit --> StorageCondition
    Inventory "1" *-- "many" StorageUnit : composition
    Inventory "1" o-- "many" FoodProduct : aggregation
    Inventory "1" o-- "many" Supplier : aggregation
    DiscountStrategy <|.. DynamicDiscountStrategy
    DiscountStrategy <|.. NoDiscountStrategy
    DynamicDiscountStrategy <|-- AggressiveDiscountStrategy
    DiscountCalculator --> DiscountStrategy : uses
    InventoryManager *-- Inventory
    InventoryManager *-- PriorityService
    InventoryManager *-- DiscountCalculator
    InventoryManager *-- SalesService
    InventoryManager *-- ReorderAdvisor
    InventoryManager *-- LossCalculator
    SalesService --> Inventory
    SalesService --> DiscountCalculator
    ReorderAdvisor --> Inventory
    LossCalculator --> DiscountCalculator
```

## 2.3 Hierarki Exception
```mermaid
classDiagram
    Exception <|-- InventoryException
    InventoryException <|-- ProductNotFoundException
    InventoryException <|-- InsufficientStockException
    InventoryException <|-- ExpiredProductException
    RuntimeException <|-- InvalidDataException
```
*Checked* (`InventoryException`) untuk kegagalan bisnis yang harus ditangani pemanggil; *unchecked* (`InvalidDataException`) untuk pelanggaran validasi data/konstruktor.

## 2.4 Sequence Diagram — Penjualan FEFO
```mermaid
sequenceDiagram
    actor Kasir
    participant UI as Main
    participant M as InventoryManager
    participant S as SalesService
    participant I as Inventory
    participant D as DiscountCalculator
    participant P as FoodProduct
    Kasir->>UI: jual(SKU, qty)
    UI->>M: sell(sku, qty)
    M->>S: sellBySku(sku, qty, today)
    S->>I: batchesBySku(sku)
    I-->>S: daftar batch
    S->>P: isSellable(today)
    alt stok layak jual < qty
        S-->>UI: InsufficientStockException
    else cukup
        S->>S: urutkan FEFO
        loop tiap batch sampai qty terpenuhi
            S->>D: finalPrice(batch, today)
            D->>P: status/umur efektif
            D-->>S: harga diskon
            S->>P: reduceStock(take)
        end
        S->>I: catat riwayat penjualan
        S-->>UI: SaleReceipt
        UI-->>Kasir: cetak struk
    end
```

## 2.5 Alur Keputusan Status & Diskon
```mermaid
flowchart TD
    A[Mulai: batch + tanggal] --> B[Hitung penalti suhu]
    B --> C[umur efektif = hari ke expired - penalti]
    C --> D{efektif <= 0?}
    D -- Ya --> E[KEDALUWARSA: tidak dijual, masuk kerugian]
    D -- Tidak --> F{<= ambang kritis?}
    F -- Ya --> G[KRITIS]
    F -- Tidak --> H{<= ambang mendekati?}
    H -- Ya --> I[MENDEKATI]
    H -- Tidak --> J[SEGAR: diskon 0%]
    G --> K[Hitung diskon dinamis]
    I --> K
    K --> L[Terapkan floor 60% pokok + pembulatan Rp100]
    L --> M[Harga akhir]
```

## 2.6 Keputusan Desain dan Prinsip
| Prinsip / Pola | Penerapan |
|---|---|
| **Single Responsibility** | Tiap service satu tugas (skor, diskon, proyeksi, reorder, kerugian, penjualan, cetak) |
| **Open/Closed** | Kategori baru = subclass baru; diskon baru = implementasi `DiscountStrategy` baru, tanpa ubah kode lama |
| **Liskov Substitution** | Semua subclass dapat dipakai di mana `FoodProduct` diharapkan |
| **Interface Segregation** | `DiscountStrategy` dan `Reportable` kecil dan fokus |
| **Dependency Inversion** | `DiscountCalculator` bergantung pada interface `DiscountStrategy` |
| **Strategy Pattern** | Aturan diskon dapat ditukar saat runtime |
| **Facade Pattern** | `InventoryManager` menyederhanakan akses UI |
| **Template Method** | `FoodProduct.getStatus()` dan `effectiveDaysLeft()` konkret, memanggil method abstrak per kategori |
| **Value Object (record)** | `SaleLine`, `SaleReceipt`, `ReorderRecommendation`, `LossLine`, dll. immutable |

## 2.7 Struktur Data (Collection)
| Collection | Dipakai untuk |
|---|---|
| `LinkedHashMap<String, FoodProduct>` | Batch per kode (akses cepat, urutan input terjaga) |
| `LinkedHashSet<String>` | Himpunan SKU unik |
| `PriorityQueue<FoodProduct>` | Antrean prioritas penjualan |
| `ArrayList` | Riwayat penjualan, struk, hasil rekomendasi, log pembuangan |
| `EnumMap<FreshnessStatus,Integer>` | Ringkasan dashboard per status |
| `Comparator` (chained) | FEFO dan pengurutan prioritas |

---

# BAGIAN 3 — OBJECT-ORIENTED PROGRAMMING (OOP)

## 3.1 Pemetaan Konsep OOP ke Kode
| Konsep | Wujud dalam program | Lokasi |
|---|---|---|
| **Class & Object** | 44 file kelas; objek batch dibuat di `DemoData` | seluruh package |
| **Constructor** | Konstruktor dengan validasi, `super(...)` pada subclass, overload `DiscountCalculator(strategy)` dan `(strategy, floorRatio)` | `FoodProduct`, `DairyProduct`, `DiscountCalculator` |
| **Encapsulation** | Semua field `private`; ubah data hanya lewat method tervalidasi (`reduceStock`, `setBasePrice`, `setCurrentTemperature`); koleksi dikembalikan `unmodifiable` | `FoodProduct`, `StorageUnit`, `Inventory` |
| **Inheritance** | `FoodProduct` → 5 subclass; `DynamicDiscountStrategy` → `AggressiveDiscountStrategy`; hierarki exception | `model`, `strategy`, `exception` |
| **Polymorphism** | *Overriding*: 8 method abstrak berperilaku beda per kategori. *Interface*: `DiscountStrategy` ditukar saat runtime. Satu `List<FoodProduct>` diproses seragam | `FoodProduct`, `DiscountCalculator`, `PriorityService` |
| **Abstraction** | `FoodProduct` (abstract class), `DiscountStrategy` & `Reportable` (interface) | `model`, `strategy` |
| **Association** | `FoodProduct` ↔ `StorageUnit`, `Supplier`; `SalesService` → `Inventory` | `model`, `service` |
| **Aggregation** | `Inventory` menampung `FoodProduct` dan `Supplier` yang dibuat di luar | `Inventory` |
| **Composition** | `Inventory` membuat dan memiliki `StorageUnit`; `InventoryManager` memiliki semua service | `Inventory.createStorageUnit`, `InventoryManager` |
| **Exception Handling** | 4 exception kustom; `try/catch` di UI; validasi atomik (stok tidak berubah jika gagal) | `exception`, `Main`, `SalesService` |
| **Collection** | Lihat 2.7 | `Inventory`, `PriorityService` |
| **Logika bisnis / keputusan** | Skor prioritas, diskon dinamis, proyeksi sell-through, reorder, kerugian, simulasi waktu | `service`, `strategy` |

## 3.2 Contoh Cuplikan Kunci
**Abstraction + Polymorphism** — subclass hanya mendefinisikan aturan, logika umum ada di induk:
```java
// FoodProduct (concrete method memanggil method abstrak)
public long effectiveDaysLeft(LocalDate today) {
    return daysToExpiry(today) - storagePenaltyDays();   // pakai getTemperatureSensitivity() milik subclass
}

// MeatProduct
@Override public double getTemperatureSensitivity() { return 1.5; }
@Override public int getCriticalThresholdDays() { return raw ? 2 : 1; }
```
**Strategy (runtime polymorphism):**
```java
m.setDiscountStrategy(new AggressiveDiscountStrategy());
double price = discountCalculator.finalPrice(batch, today);   // perilaku berubah tanpa ubah pemanggil
```

## 3.3 Cara Menjalankan
Prasyarat: **JDK 17 atau lebih baru** (diuji pada Java 21).
```bash
# Kompilasi
javac -d out $(find src -name "*.java")

# Menu interaktif
java -cp out smartfood.app.Main

# Simulasi otomatis (cocok untuk demo/screenshot)
java -cp out smartfood.app.Main demo

# Pengujian otomatis (17 skenario)
java -cp out smartfood.test.TestRunner
```
Windows PowerShell: `javac -d out (Get-ChildItem -Recurse src -Filter *.java).FullName`

## 3.4 Skenario Demo (disarankan untuk presentasi)
1. Menu **1** Dashboard → tampil peringatan suhu abnormal CH-02 dan FZ-02, batch kritis/kedaluwarsa.
2. Menu **3** Prioritas → Roti Tawar dan Dada Ayam teratas.
3. Menu **4** Harga diskon → bandingkan harga tiap kategori; lalu menu **10** ganti ke Agresif dan lihat perubahan.
4. Menu **5** Jual `DAI-001` jumlah 50 → FEFO lintas batch (B-S1 lalu B-S2).
5. Menu **7** ubah suhu `CH-01` ke 9 → lihat umur efektif seluruh isi chiller turun.
6. Menu **6** dan **12** → rekomendasi pengadaan dan laporan kerugian.
7. Menu **8** majukan 2 hari → menu **9** buang stok kedaluwarsa.

---

# BAGIAN 4 — PENGUJIAN (17 Skenario)

Tanggal acuan uji: **2026-12-02**. Seluruh skenario dijalankan otomatis oleh `TestRunner`.

| ID | Skenario | Masukan | Hasil yang diharapkan | Hasil |
|---|---|---|---|---|
| T01 | Klasifikasi status kesegaran | Susu chiller 9/4/2/0/−3 hari ke expired | Segar / Mendekati / Kritis / Kedaluwarsa / Kedaluwarsa | **Lulus** |
| T02 | Penyimpanan buruk memangkas umur | Susu 6 hari di chiller 8 C (ideal 0–5) | Umur efektif 3 hari (penalti 3), terdeteksi tidak layak simpan | **Lulus** |
| T03 | Polimorfisme kategori | Daging mentah, mie, nugget beku (3 hari) | Daging = Mendekati, Mie = Kritis, 3 kategori berbeda | **Lulus** |
| T04 | Antrean prioritas | Batch 9 hari, 2 hari, −1 hari | Expired dikeluarkan; batch 2 hari di depan dengan skor lebih tinggi | **Lulus** |
| T05 | Produk segar tanpa diskon | Susu 9 hari | Harga = Rp18.000 | **Lulus** |
| T06 | Diskon monoton | Susu 5 → 1 hari | Harga tidak pernah naik; akhir < harga dasar | **Lulus** |
| T07 | Batas harga minimum | Roti pokok 10.000, jual 10.500, strategi agresif | Harga = Rp6.000 (floor 60%) | **Lulus** |
| T08 | Tukar strategi runtime | Susu 2 hari: None / Dynamic / Aggressive | Harga: tanpa > dinamis > agresif | **Lulus** |
| T09 | Penjualan FEFO | Batch old (5, 2 hari) + new (10, 8 hari); jual 8 | 2 baris struk; old habis, new sisa 7; ada diskon | **Lulus** |
| T10 | Stok tidak cukup | Stok 5, jual 6 | `InsufficientStockException`; stok tetap 5 | **Lulus** |
| T11 | Jual batch kedaluwarsa / tidak ada | Batch expired; kode tak dikenal | `ExpiredProductException`; `ProductNotFoundException` | **Lulus** |
| T12 | Validasi data | Qty −1; harga jual < pokok; kode batch duplikat | `InvalidDataException` (3 kasus) | **Lulus** |
| T13 | Rekomendasi pengadaan | Stok 10, permintaan 10/hari, lead 2 hari | Pesan 80, urgensi TINGGI | **Lulus** |
| T14 | Tidak perlu pengadaan | Stok 80, permintaan 10/hari | Tidak ada rekomendasi | **Lulus** |
| T15 | Kerugian kedaluwarsa | 10 unit expired, pokok 14.000 | Rp140.000 | **Lulus** |
| T16 | Kerugian berisiko + mitigasi | 100 unit, 3 hari, permintaan 10/hari | 70 unit berisiko = Rp980.000; rugi setelah diskon lebih kecil; ada penghematan | **Lulus** |
| T17 | Simulasi waktu + pembuangan | Susu 2 hari; maju 2 hari; buang | Kritis → Kedaluwarsa; rugi riil Rp140.000; stok 0; log tercatat | **Lulus** |

**Ringkasan: 17 skenario, 17 lulus, 0 gagal.**

---

# BAGIAN 5 — Contoh Perhitungan (untuk dijelaskan saat presentasi)

**Es Krim Tub (FRZ-002)** disimpan di FZ-02 bersuhu −8 C (ideal −25 s/d −15), kedaluwarsa 25 hari lagi.
- Simpangan = 7 derajat; penalti = ⌈7 × 2.0⌉ = **14 hari**; umur efektif = 25 − 14 = **11 hari** → status **Kritis** (≤14).
- Rasio = 1 − 11/46 = 0.76; diskon = 0.30 × (0.3 + 0.7×0.76) = **25%** → Rp42.000 → **Rp31.500**.

**Roti Tawar tanpa pengawet** (kedaluwarsa besok) → status Kritis, diskon efektif ≈ **54%** → Rp6.400 (di atas floor Rp5.400).

**Rekomendasi Roti Tawar:** permintaan 12.1/hari, lead time 1 hari → titik pesan 36.2; stok terpakai hanya 12 → pesan **25** unit, urgensi **TINGGI**.

---

# BAGIAN 6 — Kesimpulan dan Pengembangan Lanjutan
**Kesimpulan.** Sistem berhasil menerapkan tahapan OOA → OOD → OOP secara runtut. Empat pilar OOP (Encapsulation, Inheritance, Polymorphism, Abstraction) serta Association/Aggregation/Composition, Exception Handling, dan Collection diterapkan nyata pada logika bisnis: prioritas FEFO berskor, diskon dinamis berbatas rugi, rekomendasi pengadaan berbasis proyeksi sell-through, dan kalkulasi potensi kerugian dengan simulasi waktu. Seluruh 17 skenario uji lulus.

**Pengembangan lanjutan:** penyimpanan ke database (JDBC/JPA), antarmuka JavaFX atau web (Spring Boot), pemindaian barcode, integrasi sensor suhu IoT, `Builder` untuk konstruktor produk, prakiraan permintaan musiman/hari libur, dan ekspor laporan PDF/Excel.
