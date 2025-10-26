import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Server {
    // Cổng UDP
    private static final int PORT = 9876;


    private static final Map<String, String> USERS = new HashMap<>();


    private static final String LOG_FILE =
            new File(System.getProperty("user.dir"), "login_logs.csv").getPath();

    // Ghép cặp 2 gói theo phiên (IP:port|ID)
    static class Pair { String u; String p; long ts = System.currentTimeMillis(); }
    private static final Map<String, Pair> PENDING = new ConcurrentHashMap<>();
    private static final long TIMEOUT_MS = 5000; // 5s

    public static void main(String[] args) {
        // nạp users (classpath → fallback working dir), gỡ BOM, có debug
        loadUsers();

        try (DatagramSocket socket = new DatagramSocket(PORT)) {
            System.out.println("UDP Server đang chạy tại cổng " + PORT);
            System.out.println("Working dir: " + System.getProperty("user.dir"));
            System.out.println("Đã nạp " + USERS.size() + " user");

            byte[] buf = new byte[1024];

            while (true) {
                DatagramPacket req = new DatagramPacket(buf, buf.length);
                socket.receive(req);


                String raw = new String(req.getData(), 0, req.getLength(), StandardCharsets.UTF_8).trim();
                Map<String, String> kv = parseKV(raw);

                String id   = kv.get("ID");
                String type = kv.get("TYPE");
                String data = kv.get("DATA");

                String key = req.getAddress().getHostAddress() + ":" + req.getPort() + "|" + id;

                if (id != null && type != null && data != null) {
                    Pair pair = PENDING.computeIfAbsent(key, k -> new Pair());
                    pair.ts = System.currentTimeMillis();

                    if ("U".equals(type)) pair.u = data;
                    if ("P".equals(type)) pair.p = data;

                    // đủ cả 2 gói → kiểm tra
                    if (pair.u != null && pair.p != null) {
                        System.out.println("[DEBUG] Assembled -> U=" + pair.u + ", P=" + pair.p);
                        String status = (USERS.containsKey(pair.u) &&
                                Objects.equals(USERS.get(pair.u), pair.p)) ? "SUCCESS" : "FAILURE";

                        writeLog(pair.u, req.getAddress().getHostAddress(), status);

                        byte[] resp = status.getBytes(StandardCharsets.UTF_8);
                        DatagramPacket res = new DatagramPacket(resp, resp.length, req.getAddress(), req.getPort());
                        socket.send(res);

                        System.out.println("[" + req.getAddress().getHostAddress() + "] "
                                + pair.u + " -> " + status);

                        PENDING.remove(key);
                    }
                } else {
                    System.err.println("[WARN] Gói không hợp lệ: " + raw);
                }

                // dọn rác nếu phiên quá hạn
                long now = System.currentTimeMillis();
                PENDING.entrySet().removeIf(e -> now - e.getValue().ts > TIMEOUT_MS);
            }
        } catch (IOException e) {
            System.err.println("Server lỗi: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ĐỌC USERS.CSV
    private static void loadUsers() {
        try (InputStream in = Server.class.getClassLoader().getResourceAsStream("users.csv")) {
            if (in != null) {
                readUsersFromReader(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            System.err.println("Lỗi đọc users.csv (classpath): " + e.getMessage());
        }


        if (USERS.isEmpty()) {
            File f = new File(System.getProperty("user.dir"), "users.csv");
            if (f.exists()) {
                System.out.println("[WARN] Dùng users.csv ngoài: " + f.getAbsolutePath());
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                    readUsersFromReader(br);
                } catch (IOException e) {
                    System.err.println("Lỗi đọc users.csv (working dir): " + e.getMessage());
                }
            } else {
                System.err.println("[ERROR] Không tìm thấy users.csv (classpath lẫn working dir).");
            }
        }

        // debug
        System.out.println("[DEBUG] USERS size = " + USERS.size());
        System.out.println("[DEBUG] USERS keys  = " + USERS.keySet());
    }

    private static void readUsersFromReader(BufferedReader br) throws IOException {
        String line; boolean first = true;
        while ((line = br.readLine()) != null) {
            line = line.trim();
            if (first) { line = stripBOM(line); first = false; } // gỡ BOM nếu có
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts = line.split(",", 2); // tách 1 lần
            if (parts.length == 2) {
                String u = stripBOM(parts[0].trim()); // gỡ BOM ở username
                String p = parts[1].trim();
                USERS.put(u, p);
            }
        }
    }

    private static String stripBOM(String s) {
        if (s != null && !s.isEmpty() && s.charAt(0) == '\uFEFF') return s.substring(1);
        return s;
    }

    private static Map<String, String> parseKV(String s) {
        Map<String, String> m = new HashMap<>();
        for (String part : s.split(";")) {
            int i = part.indexOf('=');
            if (i > 0) {
                String k = part.substring(0, i).trim();
                String v = part.substring(i + 1).trim();
                m.put(k, v);
            }
        }
        return m;
    }

    private static void writeLog(String username, String ip, String status) {
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        try (FileWriter fw = new FileWriter(LOG_FILE, true);
             BufferedWriter bw = new BufferedWriter(fw);
             PrintWriter out = new PrintWriter(bw)) {
            out.println(username + "," + ip + "," + ts + "," + status);
        } catch (IOException e) {
            System.err.println("Lỗi ghi log: " + e.getMessage());
        }
    }
}
