/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package baitap;

/**
 *
 * @author Admin
 */
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.text.NumberFormat;
import java.util.List;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * OptimizedSearchApp.java
 * Một phiên bản tối ưu của chương trình tìm kiếm + so sánh.
 *
 * Yêu cầu: Java 11+
 *
 * File data:
 * - ~/.osa_users.txt        -> username:salt:hash (base64)
 * - ~/.osa_remember.txt     -> last remembered username
 * - ~/.osa_saved.txt        -> saved bookmarks, pipe-separated: site|title|url|price
 * - ~/.osa_keywords.txt     -> keyword history, one per line
 *
 * Chạy: javac OptimizedSearchApp.java && java OptimizedSearchApp
 */
public class OptimizedSearchApp {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            KeywordHistory.init();
            SavedManager.init();
            UserManager.init();
            new LoginFrame();
        });
    }
}

/* ========================= USER MANAGEMENT (PBKDF2) ========================= */
class UserManager {
    private static final Path USERS_FILE = Paths.get(System.getProperty("user.home", "."), ".osa_users.txt");
    private static final Path REMEMBER_FILE = Paths.get(System.getProperty("user.home", "."), ".osa_remember.txt");
    private static final Map<String, Credential> users = new ConcurrentHashMap<>();
    private static final SecureRandom random = new SecureRandom();

    static void init() { load(); }

    private static void load() {
        users.clear();
        if (!Files.exists(USERS_FILE)) return;
        try (BufferedReader br = Files.newBufferedReader(USERS_FILE, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] p = line.split(":", 3);
                if (p.length == 3) users.put(p[0], new Credential(Base64.getDecoder().decode(p[1]), Base64.getDecoder().decode(p[2])));
            }
        } catch (IOException e) {
            System.err.println("Load users error: " + e.getMessage());
        }
    }

    private static void persist() {
        try (BufferedWriter bw = Files.newBufferedWriter(USERS_FILE, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, Credential> e : users.entrySet()) {
                String saltB = Base64.getEncoder().encodeToString(e.getValue().salt);
                String hashB = Base64.getEncoder().encodeToString(e.getValue().hash);
                bw.write(e.getKey() + ":" + saltB + ":" + hashB);
                bw.newLine();
            }
        } catch (IOException e) {
            System.err.println("Save users error: " + e.getMessage());
        }
    }

    public static boolean userExists(String user) { return users.containsKey(user); }

    public static boolean addUser(String user, char[] password) {
        if (user == null || user.isBlank() || password == null || password.length == 0) return false;
        if (users.containsKey(user)) return false;
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        byte[] hash = pbkdf2(password, salt);
        users.put(user, new Credential(salt, hash));
        persist();
        return true;
    }

    public static boolean checkLogin(String user, char[] password) {
        Credential c = users.get(user);
        if (c == null) return false;
        byte[] h = pbkdf2(password, c.salt);
        return Arrays.equals(h, c.hash);
    }

    public static void deleteUser(String user) {
        users.remove(user);
        persist();
        try { Files.deleteIfExists(REMEMBER_FILE); } catch (IOException ignored) {}
    }

    public static void saveRemembered(String user) {
        try { Files.writeString(REMEMBER_FILE, user == null ? "" : user, StandardCharsets.UTF_8); } catch (IOException ignored) {}
    }

    public static String loadRemembered() {
        if (!Files.exists(REMEMBER_FILE)) return null;
        try { return Files.readString(REMEMBER_FILE, StandardCharsets.UTF_8).trim(); } catch (IOException e) { return null; }
    }

    // VERY simple "recover": we do NOT send back plain password (since we store hash).
    // For compatibility with original behavior, we'll show an informative dialog.
    public static boolean hasUser(String user) { return users.containsKey(user); }

    private static byte[] pbkdf2(char[] password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, 65_536, 256);
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] res = skf.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return res;
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new RuntimeException("PBKDF2 not supported", e);
        }
    }

    private static class Credential {
        final byte[] salt;
        final byte[] hash;
        Credential(byte[] s, byte[] h) { this.salt = s; this.hash = h; }
    }
}


/* ========================= SAVED BOOKMARKS MANAGER ========================= */
class SavedManager {
    private static final Path FILE = Paths.get(System.getProperty("user.home", "."), ".osa_saved.txt");
    private static final List<SearchResult> saved = Collections.synchronizedList(new ArrayList<>());

    static void init() { load(); }

    private static void load() {
        saved.clear();
        if (!Files.exists(FILE)) return;
        try (BufferedReader br = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                // format: site|title|url|price
                String[] p = line.split("\\|", 4);
                if (p.length == 4) {
                    long price = 0;
                    try { price = Long.parseLong(p[3]); } catch (NumberFormatException ignored) {}
                    saved.add(new SearchResult(p[0], p[1], p[2], price));
                }
            }
        } catch (IOException e) { System.err.println("Load saved error: " + e.getMessage()); }
    }

    private static void persist() {
        try (BufferedWriter bw = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
            synchronized (saved) {
                for (SearchResult r : saved) {
                    bw.write(r.site + "|" + r.title.replace("|","/") + "|" + r.url + "|" + r.price);
                    bw.newLine();
                }
            }
        } catch (IOException e) { System.err.println("Save saved error: " + e.getMessage()); }
    }

    public static void add(SearchResult r) {
        saved.add(r);
        persist();
    }

    public static void remove(SearchResult r) {
        saved.removeIf(s -> s.site.equals(r.site) && s.url.equals(r.url) && s.title.equals(r.title) && s.price == r.price);
        persist();
    }

    public static List<SearchResult> all() { synchronized (saved) { return new ArrayList<>(saved); } }
}


/* ========================= KEYWORD HISTORY + SUGGESTIONS ========================= */
class KeywordHistory {
    private static final Path FILE = Paths.get(System.getProperty("user.home", "."), ".osa_keywords.txt");
    private static final LinkedHashSet<String> history = new LinkedHashSet<>();
    static void init() { load(); }

    private static void load() {
        history.clear();
        if (!Files.exists(FILE)) return;
        try (BufferedReader br = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            String l;
            while ((l = br.readLine()) != null) {
                if (!l.isBlank()) history.add(l.trim());
            }
        } catch (IOException e) { /* ignore */ }
    }
    private static void persist() {
        try (BufferedWriter bw = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
            for (String s : history) {
                bw.write(s);
                bw.newLine();
            }
        } catch (IOException ignored) {}
    }
    static void add(String kw) {
        if (kw == null) return;
        String t = kw.trim();
        if (t.isEmpty()) return;
        if (history.add(t)) persist();
    }
    static List<String> suggestions(String prefix) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (prefix == null || prefix.isBlank()) return List.of();
        String p = prefix.trim().toLowerCase();
        // first add history matches
        for (String k : history) if (k.toLowerCase().startsWith(p)) out.add(k);
        // limit
        List<String> l = new ArrayList<>(out);
        return l.size() <= 40 ? l : l.subList(0, 40);
    }
}


/* ========================= SEARCH SERVICE (SIMULATED, ASYNC) ========================= */
class SearchService {
    // Simulated "seller" list & URL templates
    static final Seller[] SELLERS = new Seller[] {
        new Seller("Shopee","https://shopee.vn/search?keyword=%s"),
        new Seller("Lazada","https://www.lazada.vn/catalog/?q=%s"),
        new Seller("Tiki","https://tiki.vn/search?q=%s"),
        new Seller("Sendo","https://www.sendo.vn/tim-kiem?q=%s"),
        new Seller("TheGioiDiDong","https://www.thegioididong.com/tim-kiem?key=%s")
    };

    static List<SearchResult> search(String keyword) {
        // simulate network latency & compute prices deterministically
        List<SearchResult> out = new ArrayList<>();
        if (keyword == null) return out;
        String kw = keyword.trim();
        if (kw.isEmpty()) return out;
        for (Seller s : SELLERS) {
            String url = String.format(s.urlTemplate, urlEncode(kw));
            long price = simulatePrice(kw, s.name, url);
            out.add(new SearchResult(s.name, "Tìm \"" + kw + "\" trên " + s.name, url, price));
        }
        return out;
    }

    private static String urlEncode(String s) {
        try { return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8); } catch (Exception e) { return s; }
    }

    private static long simulatePrice(String keyword, String site, String url) {
        long base = 600_000L + Math.abs(keyword.hashCode() % 4_000_000L);
        long n1 = Math.abs(site.hashCode() % 2_000_000L);
        long n2 = Math.abs(url.hashCode() % 1_000_000L);
        return base + n1/2 + n2/3;
    }

    static class Seller {
        final String name;
        final String urlTemplate;
        Seller(String n, String t) { this.name = n; this.urlTemplate = t; }
    }
}

/* ========================= SEARCH RESULT MODEL ========================= */
class SearchResult {
    public final String site;
    public final String title;
    public final String url;
    public final long price;
    public SearchResult(String site, String title, String url, long price) {
        this.site = site; this.title = title; this.url = url; this.price = price;
    }
    public String formattedPrice() {
        if (price <= 0) return "";
        NumberFormat nf = NumberFormat.getInstance(new Locale("vi","VN"));
        return nf.format(price) + " đ";
    }
}

/* ========================= LOGIN / REGISTER FRAMES ========================= */
class LoginFrame extends JFrame {
    private final JTextField userField;
    private final JPasswordField passField;
    private final JCheckBox remember;
    LoginFrame() {
        setTitle("Đăng nhập - OptimizedSearch");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(420,300);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel p = new JPanel(new BorderLayout(10,10));
        p.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));

        JLabel t = new JLabel("Đăng nhập", SwingConstants.CENTER);
        t.setFont(t.getFont().deriveFont(Font.BOLD,20f));
        p.add(t, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridLayout(3,2,8,8));
        form.add(new JLabel("Tài khoản:"));
        userField = new JTextField();
        form.add(userField);
        form.add(new JLabel("Mật khẩu:"));
        passField = new JPasswordField();
        form.add(passField);
        remember = new JCheckBox("Ghi nhớ tài khoản");
        form.add(remember);
        form.add(new JLabel());
        p.add(form, BorderLayout.CENTER);

        JPanel btns = new JPanel(new GridLayout(1,3,8,8));
        JButton login = new JButton("Đăng nhập");
        JButton reg = new JButton("Đăng ký");
        JButton forgot = new JButton("Quên mật khẩu");
        btns.add(login); btns.add(reg); btns.add(forgot);
        p.add(btns, BorderLayout.SOUTH);

        login.addActionListener(e -> doLogin());
        reg.addActionListener(e -> new RegisterDialog(this));
        forgot.addActionListener(e -> doRecover());

        String last = UserManager.loadRemembered();
        if (last != null && !last.isBlank()) { userField.setText(last); remember.setSelected(true); }

        setContentPane(p);
        setVisible(true);
    }

    private void doLogin() {
        String user = userField.getText().trim();
        char[] pw = passField.getPassword();
        if (user.isEmpty() || pw.length == 0) { JOptionPane.showMessageDialog(this,"Nhập đủ thông tin."); return; }
        if (UserManager.checkLogin(user, pw)) {
            if (remember.isSelected()) UserManager.saveRemembered(user);
            else UserManager.saveRemembered("");
            Arrays.fill(pw,'\0');
            dispose();
            new MainFrame(user);
        } else {
            Arrays.fill(pw,'\0');
            JOptionPane.showMessageDialog(this,"Sai tài khoản hoặc mật khẩu.","Lỗi",JOptionPane.ERROR_MESSAGE);
        }
    }

    private void doRecover() {
        String user = JOptionPane.showInputDialog(this,"Nhập tên tài khoản để lấy hướng dẫn khôi phục:");
        if (user == null) return;
        if (UserManager.hasUser(user)) {
            JOptionPane.showMessageDialog(this,
                    "<html>Chúng tôi không lưu mật khẩu gốc vì lý do bảo mật.<br>"
                    + "Nếu quên mật khẩu, hãy xóa tài khoản và đăng ký lại hoặc chọn mật khẩu mới.</html>",
                    "Hướng dẫn", JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(this,"Không tìm thấy tài khoản.","Lỗi", JOptionPane.WARNING_MESSAGE);
        }
    }
}

class RegisterDialog extends JDialog {
    private final JTextField user;
    private final JPasswordField pass;
    private final JPasswordField pass2;
    RegisterDialog(JFrame owner) {
        super(owner,"Đăng ký", true);
        setSize(360,240);
        setLocationRelativeTo(owner);
        setLayout(new BorderLayout(10,10));
        JPanel f = new JPanel(new GridLayout(4,2,8,8));
        f.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));
        f.add(new JLabel("Tên tài khoản:")); user = new JTextField(); f.add(user);
        f.add(new JLabel("Mật khẩu:")); pass = new JPasswordField(); f.add(pass);
        f.add(new JLabel("Nhập lại mật khẩu:")); pass2 = new JPasswordField(); f.add(pass2);
        JButton ok = new JButton("Đăng ký"); JButton cancel = new JButton("Hủy");
        f.add(ok); f.add(cancel);
        add(f, BorderLayout.CENTER);
        ok.addActionListener(e -> doRegister());
        cancel.addActionListener(e -> dispose());
        setVisible(true);
    }
    private void doRegister() {
        String u = user.getText().trim();
        char[] p = pass.getPassword();
        char[] p2 = pass2.getPassword();
        if (u.isEmpty() || p.length==0) { JOptionPane.showMessageDialog(this,"Không được để trống."); return; }
        if (!Arrays.equals(p,p2)) { JOptionPane.showMessageDialog(this,"Mật khẩu không khớp."); Arrays.fill(p, '\0'); Arrays.fill(p2,'\0'); return; }
        if (UserManager.userExists(u)) { JOptionPane.showMessageDialog(this,"Tài khoản đã tồn tại."); return; }
        boolean ok = UserManager.addUser(u,p);
        Arrays.fill(p,'\0'); Arrays.fill(p2,'\0');
        if (ok) { JOptionPane.showMessageDialog(this,"Đăng ký thành công."); dispose(); } else { JOptionPane.showMessageDialog(this,"Lỗi khi đăng ký."); }
    }
}

/* ========================= MAIN APPLICATION FRAME ========================= */
class MainFrame extends JFrame {
    private final String username;
    private final JTextField keywordField = new JTextField();
    private final JButton searchBtn = new JButton("Tìm");
    private final JTable resultsTable;
    private final DefaultTableModel resultsModel;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);
    private List<SearchResult> lastResults = Collections.synchronizedList(new ArrayList<>());
    private final JPopupMenu tablePopup = new JPopupMenu();

    MainFrame(String user) {
        this.username = user;
        setTitle("Tìm kiếm & so sánh - " + user);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(980,640));
        setLocationRelativeTo(null);

        // Top panel
        JPanel top = new JPanel(new BorderLayout(8,8));
        JLabel title = new JLabel("Tìm kiếm & so sánh sản phẩm", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD,22f));
        top.add(title, BorderLayout.NORTH);

        JPanel searchRow = new JPanel();
        keywordField.setColumns(30);
        searchRow.add(new JLabel("Từ khóa: "));
        searchRow.add(keywordField);
        searchRow.add(searchBtn);
        JButton bookmarksBtn = new JButton("Bookmarks");
        searchRow.add(bookmarksBtn);

        top.add(searchRow, BorderLayout.CENTER);

        // Table: Site | Title | Price | URL
        resultsModel = new DefaultTableModel(new Object[]{"Site","Title","Price","URL"},0) {
            @Override public boolean isCellEditable(int row,int col){return false;}
        };
        resultsTable = new JTable(resultsModel);
        resultsTable.setAutoCreateRowSorter(true);
        resultsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        resultsTable.setFillsViewportHeight(true);
        resultsTable.getColumnModel().getColumn(2).setPreferredWidth(100);
        resultsTable.getColumnModel().getColumn(3).setPreferredWidth(360);

        JScrollPane center = new JScrollPane(resultsTable);

        // Compare panel
        JButton compareBtn = new JButton("So sánh giá");
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottom.add(compareBtn);

        // popup menu
        JMenuItem openItem = new JMenuItem("Mở URL");
        JMenuItem saveItem = new JMenuItem("Lưu bookmark");
        JMenuItem copyUrl = new JMenuItem("Sao chép URL");
        tablePopup.add(openItem); tablePopup.add(saveItem); tablePopup.add(copyUrl);

        resultsTable.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { showPopup(e); }
            @Override public void mouseReleased(MouseEvent e) { showPopup(e); }
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) openSelectedUrl();
            }
            private void showPopup(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    int r = resultsTable.rowAtPoint(e.getPoint());
                    if (r >= 0) {
                        resultsTable.setRowSelectionInterval(r,r);
                        tablePopup.show(resultsTable,e.getX(),e.getY());
                    }
                }
            }
        });

        openItem.addActionListener(e -> openSelectedUrl());
        saveItem.addActionListener(e -> saveSelected());
        copyUrl.addActionListener(e -> copySelectedUrl());

        // assemble
        setLayout(new BorderLayout(8,8));
        add(top, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        // actions
        searchBtn.addActionListener(e -> doSearch());
        keywordField.addActionListener(e -> doSearch());
        bookmarksBtn.addActionListener(e -> showBookmarksDialog());
        compareBtn.addActionListener(e -> showCompareDialog());

        // suggestion popup
        JPopupMenu suggestPopup = new JPopupMenu();
        JList<String> sugList = new JList<>();
        suggestPopup.add(new JScrollPane(sugList));
        keywordField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { updateSug(); }
            @Override public void removeUpdate(DocumentEvent e) { updateSug(); }
            @Override public void changedUpdate(DocumentEvent e) { updateSug(); }
            private void updateSug() {
                String t = keywordField.getText().trim();
                if (t.isEmpty()) { suggestPopup.setVisible(false); return; }
                List<String> s = KeywordHistory.suggestions(t);
                if (s.isEmpty()) { suggestPopup.setVisible(false); return; }
                sugList.setListData(s.toArray(new String[0]));
                sugList.setVisibleRowCount(Math.min(8,s.size()));
                suggestPopup.setPopupSize(keywordField.getWidth()+20, Math.min(200, sugList.getPreferredScrollableViewportSize().height));
                suggestPopup.show(keywordField, 0, keywordField.getHeight());
                sugList.addMouseListener(new MouseAdapter() {
                    @Override public void mouseClicked(MouseEvent e) {
                        if (e.getClickCount() == 2) {
                            String val = sugList.getSelectedValue();
                            if (val != null) { keywordField.setText(val); suggestPopup.setVisible(false); }
                        }
                    }
                });
            }
        });

        setVisible(true);
    }

    private void doSearch() {
        String kw = keywordField.getText().trim();
        if (kw.isBlank()) { JOptionPane.showMessageDialog(this,"Nhập từ khóa."); return; }
        KeywordHistory.add(kw);
        // run search in background
        searchBtn.setEnabled(false);
        resultsModel.setRowCount(0);
        SwingWorker<List<SearchResult>, Void> worker = new SwingWorker<>() {
            @Override protected List<SearchResult> doInBackground() {
                // simulate delay
                try { Thread.sleep(300); } catch (InterruptedException ignored) {}
                return SearchService.search(kw);
            }
            @Override protected void done() {
                try {
                    List<SearchResult> res = get();
                    lastResults = res;
                    for (SearchResult r : res) {
                        resultsModel.addRow(new Object[]{r.site, r.title, r.formattedPrice(), r.url});
                    }
                } catch (Exception e) {
                    JOptionPane.showMessageDialog(MainFrame.this, "Lỗi khi truy vấn: " + e.getMessage());
                } finally { searchBtn.setEnabled(true); }
            }
        };
        worker.execute();
    }

    private void openSelectedUrl() {
        int r = resultsTable.getSelectedRow();
        if (r < 0) return;
        int modelRow = resultsTable.convertRowIndexToModel(r);
        String url = (String) resultsModel.getValueAt(modelRow, 3);
        try { Desktop.getDesktop().browse(new URI(url)); } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Không mở được: " + e.getMessage());
        }
    }

    private void saveSelected() {
        int r = resultsTable.getSelectedRow();
        if (r < 0) { JOptionPane.showMessageDialog(this,"Chọn 1 dòng để lưu."); return; }
        int modelRow = resultsTable.convertRowIndexToModel(r);
        String site = (String) resultsModel.getValueAt(modelRow, 0);
        String title = (String) resultsModel.getValueAt(modelRow, 1);
        String url = (String) resultsModel.getValueAt(modelRow, 3);
        String priceStr = (String) resultsModel.getValueAt(modelRow, 2);
        long price = 0;
        try {
            price = parsePrice(priceStr);
        } catch (Exception ignored) {}
        SavedManager.add(new SearchResult(site, title, url, price));
        JOptionPane.showMessageDialog(this,"Đã lưu bookmark: " + site);
    }

    private void copySelectedUrl() {
        int r = resultsTable.getSelectedRow();
        if (r < 0) return;
        int modelRow = resultsTable.convertRowIndexToModel(r);
        String url = (String) resultsModel.getValueAt(modelRow, 3);
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(url), null);
        JOptionPane.showMessageDialog(this,"Đã sao chép URL.");
    }

    private long parsePrice(String priceStr) {
        if (priceStr == null || priceStr.isBlank()) return 0;
        String clean = priceStr.replace(".", "").replace("đ", "").replace(" ", "").trim();
        return Long.parseLong(clean);
    }

    private void showBookmarksDialog() {
        List<SearchResult> saved = SavedManager.all();
        if (saved.isEmpty()) { JOptionPane.showMessageDialog(this,"Chưa có bookmark nào."); return; }
        JDialog d = new JDialog(this,"Bookmarks", true);
        d.setSize(700,400); d.setLocationRelativeTo(this);
        DefaultTableModel m = new DefaultTableModel(new Object[]{"Site","Title","Price","URL"},0) {
            @Override public boolean isCellEditable(int r,int c){return false;}
        };
        JTable t = new JTable(m);
        for (SearchResult s : saved) m.addRow(new Object[]{s.site, s.title, s.formattedPrice(), s.url});
        JScrollPane sp = new JScrollPane(t);
        JPanel bp = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton del = new JButton("Xóa bookmark"); JButton close = new JButton("Đóng");
        bp.add(del); bp.add(close);
        del.addActionListener(e -> {
            int row = t.getSelectedRow();
            if (row < 0) { JOptionPane.showMessageDialog(d,"Chọn bookmark để xóa."); return; }
            int mr = t.convertRowIndexToModel(row);
            SearchResult sr = saved.get(mr);
            int conf = JOptionPane.showConfirmDialog(d,"Xóa bookmark này?","Xác nhận",JOptionPane.YES_NO_OPTION);
            if (conf == JOptionPane.YES_OPTION) {
                SavedManager.remove(sr);
                m.removeRow(mr);
                saved.remove(mr);
            }
        });
        close.addActionListener(e -> d.dispose());
        d.setLayout(new BorderLayout()); d.add(sp, BorderLayout.CENTER); d.add(bp, BorderLayout.SOUTH);
        d.setVisible(true);
    }

    private void showCompareDialog() {
        if (lastResults == null || lastResults.isEmpty()) { JOptionPane.showMessageDialog(this,"Chưa có dữ liệu để so sánh."); return; }
        JDialog d = new JDialog(this,"So sánh giá", true);
        d.setSize(700,420); d.setLocationRelativeTo(this);
        JPanel p = new JPanel(new BorderLayout(8,8));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JComboBox<String> site1 = new JComboBox<>(), site2 = new JComboBox<>();
        Set<String> sites = new LinkedHashSet<>();
        for (SearchResult r : lastResults) sites.add(r.site);
        for (String s: sites) { site1.addItem(s); site2.addItem(s); }
        top.add(new JLabel("Web 1:")); top.add(site1);
        top.add(new JLabel("Web 2:")); top.add(site2);
        JButton btn = new JButton("So sánh");
        top.add(btn);
        JTextArea out = new JTextArea(); out.setEditable(false);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(out), BorderLayout.CENTER);
        btn.addActionListener(e -> {
            String s1 = (String)site1.getSelectedItem(), s2 = (String)site2.getSelectedItem();
            if (s1 == null || s2 == null) { JOptionPane.showMessageDialog(d,"Chọn đủ 2 web."); return; }
            if (s1.equals(s2)) { JOptionPane.showMessageDialog(d,"Chọn 2 web khác nhau."); return; }
            SearchResult r1 = cheapestForSite(s1), r2 = cheapestForSite(s2);
            if (r1==null || r2==null) { JOptionPane.showMessageDialog(d,"Không có dữ liệu giá cho web đã chọn."); return; }
            StringBuilder sb = new StringBuilder();
            sb.append(s1).append(": ").append(r1.formattedPrice()).append("\n");
            sb.append(s2).append(": ").append(r2.formattedPrice()).append("\n\n");
            if (r1.price == r2.price) sb.append("Giá bằng nhau.");
            else {
                SearchResult cheap = r1.price < r2.price ? r1 : r2;
                SearchResult exp = r1.price < r2.price ? r2 : r1;
                long diff = exp.price - cheap.price;
                sb.append("Web rẻ hơn: ").append(cheap.site).append(" (rẻ hơn ").append(NumberFormat.getInstance(new Locale("vi","VN")).format(diff)).append(" đ)");
            }
            out.setText(sb.toString());
        });
        d.setContentPane(p);
        d.setVisible(true);
    }

    private SearchResult cheapestForSite(String site) {
        SearchResult best = null;
        for (SearchResult r : lastResults) {
            if (!r.site.equals(site)) continue;
            if (best == null || r.price < best.price) best = r;
        }
        return best;
    }
}
