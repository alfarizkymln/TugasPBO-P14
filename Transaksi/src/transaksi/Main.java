/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package transaksi;

/**
 *
 * @author maula
 */
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Scanner;

public class Main {

    static Scanner input = new Scanner(System.in);

    // Format angka ke Rupiah Indonesia (contoh: Rp 8.000)
    public static String formatRupiah(double nominal) {
        NumberFormat nf = NumberFormat.getInstance(new Locale("id", "ID"));
        nf.setMaximumFractionDigits(0);
        return "Rp " + nf.format(nominal);
    }

    // Generate Kode Transaksi otomatis (TRS001, TRS002, dst.)
    public static String generateKodeTransaksi(Connection conn) throws SQLException {
        String sql = "SELECT COUNT(*) AS jumlah FROM transaksi";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) {
                int urutan = rs.getInt("jumlah") + 1;
                return String.format("TRS%03d", urutan);
            }
        }
        return "TRS001";
    }

    // 1. INPUT DATA BARANG (STOK AWAL)
    public static void inputDataBarang() {
        System.out.println("\n=== INPUT DATA BARANG ===");
        System.out.print("ID Barang   : ");
        String id = input.nextLine().trim().toUpperCase();
        System.out.print("Nama Barang : ");
        String nama = input.nextLine().trim();
        System.out.print("Harga       : ");
        double harga = Double.parseDouble(input.nextLine().trim());
        System.out.print("Stok        : ");
        int stok = Integer.parseInt(input.nextLine().trim());

        Barang brg = new Barang(id, nama, harga, stok);

        String sql = "INSERT INTO barang (id_barang, nama_barang, harga, stok) VALUES (?, ?, ?, ?) "
                   + "ON DUPLICATE KEY UPDATE nama_barang = VALUES(nama_barang), harga = VALUES(harga), stok = VALUES(stok)";

        try (Connection conn = KoneksiDB.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, brg.getIdBarang());
            ps.setString(2, brg.getNamaBarang());
            ps.setDouble(3, brg.getHarga());
            ps.setInt(4, brg.getStok());
            ps.executeUpdate();

            System.out.println("Data barang berhasil disimpan!");
        } catch (SQLException e) {
            System.out.println("Gagal menyimpan data barang: " + e.getMessage());
        }
    }

    // 2. TRANSAKSI PENJUALAN (MEMBER / REGULER + BUNDLING / SATUAN)
    public static void transaksiPenjualan() {
        System.out.println("\n=== TRANSAKSI PENJUALAN ===");
        System.out.print("Kode Member (kosong jika non-member): ");
        String kodeMember = input.nextLine().trim();

        // Penerapan Polymorphism Interface Transaksi
        Transaksi transaksi;
        boolean isMember = !kodeMember.isEmpty();
        if (isMember) {
            transaksi = new PenjualanMember();
        } else {
            transaksi = new PenjualanReguler();
        }
        transaksi.prosesTransaksi();

        System.out.print("Pilih Paket Bundling? (Y/T): ");
        String pilihBundling = input.nextLine().trim();

        String idBarangTerpilih = "BRG001";
        String namaItemStruk = "";
        int jumlahBeli = 1;
        double hargaSatuan = 0;
        double totalBelanja = 0;

        try (Connection conn = KoneksiDB.getConnection()) {
            if (conn == null) return;

            if (pilihBundling.equalsIgnoreCase("Y")) {
                System.out.println("Pilih Paket: 1. Hemat Sehat (Aqua + Roti) Rp 8.000");
                System.out.print("Masukkan pilihan paket (1): ");
                String paket = input.nextLine().trim();

                if (paket.equals("1")) {
                    totalBelanja = 8000;
                    hargaSatuan = 8000;
                    jumlahBeli = 1;

                    // Ambil nama barang dari DB jika BRG001 tersedia
                    String qBarang = "SELECT nama_barang, stok FROM barang WHERE id_barang = ?";
                    try (PreparedStatement psCek = conn.prepareStatement(qBarang)) {
                        psCek.setString(1, idBarangTerpilih);
                        try (ResultSet rs = psCek.executeQuery()) {
                            if (rs.next()) {
                                namaItemStruk = rs.getString("nama_barang");
                                Barang brg = new Barang(idBarangTerpilih, namaItemStruk, hargaSatuan, rs.getInt("stok"));
                                brg.kurangiStok(jumlahBeli);

                                // Update stok di database
                                try (PreparedStatement psUpd = conn.prepareStatement("UPDATE barang SET stok = ? WHERE id_barang = ?")) {
                                    psUpd.setInt(1, brg.getStok());
                                    psUpd.setString(2, brg.getIdBarang());
                                    psUpd.executeUpdate();
                                }
                            } else {
                                namaItemStruk = "Aqua 600ml";
                            }
                        }
                    }
                }
            } else {
                // Jika non-bundling (input ID barang & jumlah manual)
                System.out.print("Masukkan ID Barang : ");
                idBarangTerpilih = input.nextLine().trim().toUpperCase();
                System.out.print("Jumlah Beli        : ");
                jumlahBeli = Integer.parseInt(input.nextLine().trim());

                String qBarang = "SELECT nama_barang, harga, stok FROM barang WHERE id_barang = ?";
                try (PreparedStatement psCek = conn.prepareStatement(qBarang)) {
                    psCek.setString(1, idBarangTerpilih);
                    try (ResultSet rs = psCek.executeQuery()) {
                        if (rs.next()) {
                            namaItemStruk = rs.getString("nama_barang");
                            hargaSatuan = rs.getDouble("harga");
                            Barang brg = new Barang(idBarangTerpilih, namaItemStruk, hargaSatuan, rs.getInt("stok"));
                            brg.kurangiStok(jumlahBeli);
                            totalBelanja = hargaSatuan * jumlahBeli;

                            try (PreparedStatement psUpd = conn.prepareStatement("UPDATE barang SET stok = ? WHERE id_barang = ?")) {
                                psUpd.setInt(1, brg.getStok());
                                psUpd.setString(2, brg.getIdBarang());
                                psUpd.executeUpdate();
                            }
                        } else {
                            System.out.println("Barang tidak ditemukan di database!");
                            return;
                        }
                    }
                }
            }

            // Perhitungan diskon member 10%
            double diskon = isMember ? (totalBelanja * 0.10) : 0;
            double totalBayar = totalBelanja - diskon;

            System.out.println("Total Belanja : " + formatRupiah(totalBelanja));
            System.out.println("Diskon Member : " + formatRupiah(diskon));
            System.out.println("Total Bayar   : " + formatRupiah(totalBayar));
            System.out.print("Metode Bayar  : ");
            String metodeBayar = input.nextLine().trim();

            String kodeTransaksi = generateKodeTransaksi(conn);
            String statusMember = isMember ? "MEMBER" : "REGULER";

            // Simpan ke tabel transaksi
            String sqlTransaksi = "INSERT INTO transaksi (kode_transaksi, total, diskon, total_bayar, metode_pembayaran, status_member) "
                                + "VALUES (?, ?, ?, ?, ?, ?)";
            int idTransaksiBaru = 0;
            try (PreparedStatement psTrx = conn.prepareStatement(sqlTransaksi, Statement.RETURN_GENERATED_KEYS)) {
                psTrx.setString(1, kodeTransaksi);
                psTrx.setDouble(2, totalBelanja);
                psTrx.setDouble(3, diskon);
                psTrx.setDouble(4, totalBayar);
                psTrx.setString(5, metodeBayar);
                psTrx.setString(6, statusMember);
                psTrx.executeUpdate();

                try (ResultSet rsKey = psTrx.getGeneratedKeys()) {
                    if (rsKey.next()) {
                        idTransaksiBaru = rsKey.getInt(1);
                    }
                }
            }

            // Simpan ke tabel detail_transaksi (jika ID barang ada di tabel barang)
            try (PreparedStatement psCekBrg = conn.prepareStatement("SELECT 1 FROM barang WHERE id_barang = ?")) {
                psCekBrg.setString(1, idBarangTerpilih);
                try (ResultSet rsCek = psCekBrg.executeQuery()) {
                    if (rsCek.next() && idTransaksiBaru > 0) {
                        String sqlDetail = "INSERT INTO detail_transaksi (id_transaksi, id_barang, jumlah, harga, subtotal) "
                                         + "VALUES (?, ?, ?, ?, ?)";
                        try (PreparedStatement psDet = conn.prepareStatement(sqlDetail)) {
                            psDet.setInt(1, idTransaksiBaru);
                            psDet.setString(2, idBarangTerpilih);
                            psDet.setInt(3, jumlahBeli);
                            psDet.setDouble(4, hargaSatuan);
                            psDet.setDouble(5, totalBelanja);
                            psDet.executeUpdate();
                        }
                    }
                }
            }

            // Cetak Struk Transaksi
            String tanggalSekarang = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"));
            System.out.println("\n=== STRUK TRANSAKSI ===");
            System.out.println("No. Transaksi : " + kodeTransaksi);
            System.out.println("Tanggal       : " + tanggalSekarang);
            System.out.println("Item          : " + namaItemStruk + " x " + jumlahBeli);
            System.out.println("Total         : " + formatRupiah(totalBelanja));
            System.out.println("Diskon        : " + formatRupiah(diskon));
            System.out.println("Bayar         : " + formatRupiah(totalBayar));
            System.out.println("Terima Kasih.");

        } catch (IllegalArgumentException e) {
            System.out.println("Error: " + e.getMessage());
        } catch (SQLException e) {
            System.out.println("Error Database: " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        while (true) {
            System.out.println("\n=== MENU MINIMARKET ===");
            System.out.println("1. Input Data Barang (Stok Awal)");
            System.out.println("2. Transaksi Penjualan");
            System.out.println("0. Keluar");
            System.out.print("Pilih menu: ");
            String pilihan = input.nextLine().trim();

            switch (pilihan) {
                case "1":
                    inputDataBarang();
                    break;
                case "2":
                    transaksiPenjualan();
                    break;
                case "0":
                    System.out.println("Program selesai.");
                    return;
                default:
                    System.out.println("Pilihan tidak valid.");
            }
        }
    }
}