Letakkan file driver JDBC MySQL di folder ini agar aplikasi terhubung ke XAMPP/MySQL:

  mysql-connector-j-8.x.x.jar  (atau mysql-connector-j-9.x.x.jar)

Unduh dari:
  https://dev.mysql.com/downloads/connector/j/  (pilih Platform Independent -> ZIP, ambil file .jar di dalamnya)
atau dari Maven Central:
  https://repo1.maven.org/maven2/com/mysql/cj/mysql-connector-j/

Jika file .jar belum ada atau server MySQL XAMPP belum dinyalakan,
aplikasi otomatis berjalan dalam mode In-Memory Fallback dengan DemoData.
