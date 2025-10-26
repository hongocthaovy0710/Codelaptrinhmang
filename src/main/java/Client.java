import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class Client extends JFrame {
    private static final String SERVER_ADDRESS = "127.0.0.1";
    private static final int SERVER_PORT = 9876;
    private static final int MAX_ATTEMPTS = 3;

    // --- UI rút gọn để mẫu chạy luôn ---
    private JTextField usernameField = new JTextField(18);
    private JPasswordField passwordField = new JPasswordField(18);
    private JLabel statusLabel = new JLabel("Nhập user & pass, nhấn Đăng nhập.");
    private JButton btnLogin = new JButton("Đăng nhập");
    private int loginAttempts = 0;

    public Client() {
        setTitle("UDP Login — GK3 (2 packets)");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6,6,6,6);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx=0; g.gridy=0; add(new JLabel("Tài khoản:"), g);
        g.gridx=1; add(usernameField, g);
        g.gridx=0; g.gridy=1; add(new JLabel("Mật khẩu:"), g);
        g.gridx=1; add(passwordField, g);
        g.gridx=0; g.gridy=2; g.gridwidth=2; add(statusLabel, g);
        g.gridy=3; add(btnLogin, g);

        btnLogin.addActionListener(e -> handleLogin());
        getRootPane().setDefaultButton(btnLogin);

        pack(); setLocationRelativeTo(null); setVisible(true);
    }


    private void handleLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (username.isEmpty() || password.isEmpty()) {
            setStatus("Không được để trống!", true);
            return;
        }

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(6000);
            InetAddress addr = InetAddress.getByName(SERVER_ADDRESS);


            String id = UUID.randomUUID().toString() + "_" + System.currentTimeMillis();


            String msgU = "ID=" + id + ";TYPE=U;DATA=" + username;
            String msgP = "ID=" + id + ";TYPE=P;DATA=" + password;


            socket.send(new DatagramPacket(msgU.getBytes(StandardCharsets.UTF_8),
                    msgU.length(), addr, SERVER_PORT));
            socket.send(new DatagramPacket(msgP.getBytes(StandardCharsets.UTF_8),
                    msgP.length(), addr, SERVER_PORT));


            byte[] recv = new byte[1024];
            DatagramPacket rp = new DatagramPacket(recv, recv.length);
            socket.receive(rp);

            String resp = new String(rp.getData(), 0, rp.getLength(), StandardCharsets.UTF_8);

            if ("SUCCESS".equals(resp)) {
                JOptionPane.showMessageDialog(this, "Đăng nhập thành công. Chào " + username + "!");
                System.exit(0);
            } else {
                loginAttempts++;
                int remain = MAX_ATTEMPTS - loginAttempts;
                setStatus("Sai! Còn lại " + remain + " lần.", true);
                if (remain <= 0) {
                    JOptionPane.showMessageDialog(this, "Bạn đã nhập sai quá 3 lần.");
                    System.exit(0);
                }
            }

        } catch (SocketTimeoutException ex) {
            setStatus("Server không phản hồi (có thể mất gói). Thử lại nhé!", true);
        } catch (IOException ex) {
            setStatus("Lỗi mạng: " + ex.getMessage(), true);
        }
    }

    private void setStatus(String s, boolean error) {
        statusLabel.setText(s);
        statusLabel.setForeground(error ? Color.RED : Color.DARK_GRAY);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(Client::new);
    }
}
