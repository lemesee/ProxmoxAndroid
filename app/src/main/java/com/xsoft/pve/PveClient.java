/**
 * Proxmox VE API 客户端，封装登录认证和 REST API 调用
 *
 * @author wei
 */
package com.xsoft.pve;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Proxmox VE API 客户端
 *
 * 用法:
 *   PveClient client = new PveClient("192.168.1.252", 8006);
 *   client.login("root", "password");
 *   JSONObject status = client.getNodes().get("pve").getStatus().getRest()
 *                          .getResponse().getJSONObject("data");
 */
public class PveClient {

    private final String hostname;
    private final int port;
    private String ticket;
    private String csrfToken;
    private String lastError;

    public PveClient(String hostname, int port) {
        this.hostname = hostname;
        this.port = port;
        initSslTrust();
    }

    /** 拷贝构造，共享认证信息 */
    public PveClient(PveClient other) {
        this.hostname = other.hostname;
        this.port = other.port;
        this.ticket = other.ticket;
        this.csrfToken = other.csrfToken;
    }

    // ---- 认证 ----

    /**
     * 登录 Proxmox VE
     * POST /api2/json/access/ticket
     */
    public Result login(String username, String password) throws JSONException {
        try {
            // Proxmox 要求 user@realm 格式，如 root@pam
            if (!username.contains("@")) {
                username = username + "@pam";
            }

            StringBuilder params = new StringBuilder();
            params.append("username=").append(URLEncoder.encode(username, "UTF-8"));
            params.append("&password=").append(URLEncoder.encode(password, "UTF-8"));

            HttpURLConnection conn = createConnection("/api2/json/access/ticket", "POST");
            writeBody(conn, params.toString());

            int code = conn.getResponseCode();
            String reason = conn.getResponseMessage();
            JSONObject body = readResponse(conn);

            if (code >= 200 && code < 300 && body != null) {
                JSONObject data = body.getJSONObject("data");
                this.ticket = data.getString("ticket");
                this.csrfToken = data.getString("CSRFPreventionToken");
            }

            return new Result(code, reason, body);
        } catch (JSONException e) {
            throw e;
        } catch (Exception e) {
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            return new Result(0, lastError);
        }
    }

    public String getLastError() {
        return lastError;
    }

    // ---- Fluent API 入口 ----

    public PVENodes getNodes() {
        return new PVENodes(this);
    }

    /** 获取节点名称列表 */
    public java.util.List<String> getNodeNames() {
        java.util.List<String> names = new java.util.ArrayList<>();
        try {
            Result r = get("/nodes");
            if (r.getResponse() != null) {
                org.json.JSONArray arr = r.getResponse().getJSONArray("data");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    String status = obj.optString("status", "offline");
                    if ("online".equals(status)) {
                        names.add(obj.getString("node"));
                    }
                }
            }
        } catch (Exception ignored) {}
        return names;
    }

    public PVEVersion getVersion() {
        return new PVEVersion(this);
    }

    // ---- 内部 HTTP 方法 ----

    Result get(String path) {
        try {
            HttpURLConnection conn = createConnection("/api2/json" + path, "GET");
            int code = conn.getResponseCode();
            String reason = conn.getResponseMessage();
            JSONObject body = readResponse(conn);
            return new Result(code, reason, body);
        } catch (Exception e) {
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            return new Result(0, lastError);
        }
    }

    Result post(String path) {
        try {
            HttpURLConnection conn = createConnection("/api2/json" + path, "POST");
            if (csrfToken != null) {
                conn.setRequestProperty("CSRFPreventionToken", csrfToken);
            }
            writeBody(conn, "");
            int code = conn.getResponseCode();
            String reason = conn.getResponseMessage();
            JSONObject body = readResponse(conn);
            return new Result(code, reason, body);
        } catch (Exception e) {
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            return new Result(0, lastError);
        }
    }

    // ---- HTTP 基础设施 ----

    private HttpURLConnection createConnection(String apiPath, String method) throws Exception {
        URL url = new URL("https://" + hostname + ":" + port + apiPath);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        if (ticket != null) {
            conn.setRequestProperty("Cookie", "PVEAuthCookie=" + ticket);
        }
        if ("POST".equals(method)) {
            conn.setDoOutput(true);
        }
        return conn;
    }

    private void writeBody(HttpURLConnection conn, String body) throws Exception {
        if (body != null && !body.isEmpty()) {
            byte[] bytes = body.getBytes("UTF-8");
            conn.setRequestProperty("Content-Length", String.valueOf(bytes.length));
            conn.getOutputStream().write(bytes);
            conn.getOutputStream().flush();
        } else if ("POST".equals(conn.getRequestMethod())) {
            conn.setRequestProperty("Content-Length", "0");
            conn.getOutputStream().write(new byte[0]);
        }
    }

    private JSONObject readResponse(HttpURLConnection conn) {
        try {
            BufferedReader reader;
            try {
                reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            } catch (Exception e) {
                reader = new BufferedReader(new InputStreamReader(conn.getErrorStream(), "UTF-8"));
            }
            if (reader == null) return null;
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            String responseStr = sb.toString().trim();
            if (responseStr.isEmpty()) return null;
            return new JSONObject(responseStr);
        } catch (Exception e) {
            return null;
        }
    }

    /** 信任所有 SSL 证书（Proxmox 常使用自签名证书） */
    private void initSslTrust() {
        try {
            TrustManager[] trustAll = new TrustManager[]{
                    new X509TrustManager() {
                        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                        public void checkClientTrusted(X509Certificate[] certs, String authType) {}
                        public void checkServerTrusted(X509Certificate[] certs, String authType) {}
                    }
            };
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, trustAll, new SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier((hostname, session) -> true);
        } catch (Exception ignored) {}
    }

    // ================================================================
    //  Fluent API 内部类
    // ================================================================

    // ---- /version ----

    public static class PVEVersion {
        private final PveClient client;
        PVEVersion(PveClient client) { this.client = client; }

        public Result version() { return client.get("/version"); }
    }

    // ---- /nodes ----

    public static class PVENodes {
        private final PveClient client;
        PVENodes(PveClient client) { this.client = client; }

        public PVENode get(String node) { return new PVENode(client, node); }
    }

    // ---- /nodes/{node} ----

    public static class PVENode {
        private final PveClient client;
        private final String node;
        PVENode(PveClient client, String node) { this.client = client; this.node = node; }

        public PVENodeStatus getStatus() { return new PVENodeStatus(client, node); }
        public PVEQemu getQemu() { return new PVEQemu(client, node); }
        public PVELxc getLxc() { return new PVELxc(client, node); }
    }

    // ---- /nodes/{node}/status ----

    public static class PVENodeStatus {
        private final PveClient client;
        private final String node;
        PVENodeStatus(PveClient client, String node) { this.client = client; this.node = node; }

        public Result getRest() { return client.get("/nodes/" + node + "/status"); }
    }

    // ---- /nodes/{node}/qemu ----

    public static class PVEQemu {
        private final PveClient client;
        private final String node;
        PVEQemu(PveClient client, String node) { this.client = client; this.node = node; }

        public Result vmlist() { return client.get("/nodes/" + node + "/qemu"); }
        public PVEQemuVm get(int vmid) { return new PVEQemuVm(client, node, vmid); }
    }

    // ---- /nodes/{node}/qemu/{vmid} ----

    public static class PVEQemuVm {
        private final PveClient client;
        private final String node;
        private final int vmid;
        PVEQemuVm(PveClient client, String node, int vmid) {
            this.client = client; this.node = node; this.vmid = vmid;
        }

        public PVEQemuVmStatus getStatus() { return new PVEQemuVmStatus(client, node, vmid); }
    }

    // ---- /nodes/{node}/qemu/{vmid}/status ----

    public static class PVEQemuVmStatus {
        private final PveClient client;
        private final String basePath;
        PVEQemuVmStatus(PveClient client, String node, int vmid) {
            this.client = client;
            this.basePath = "/nodes/" + node + "/qemu/" + vmid + "/status";
        }

        public PVEQemuVmStatusCurrent getCurrent() { return new PVEQemuVmStatusCurrent(client, basePath); }
        public PVEQemuVmStart getStart() { return new PVEQemuVmStart(client, basePath); }
        public PVEQemuVmStop getStop() { return new PVEQemuVmStop(client, basePath); }
        public PVEQemuVmShutdown getShutdown() { return new PVEQemuVmShutdown(client, basePath); }
        public PVEQemuVmReset getReset() { return new PVEQemuVmReset(client, basePath); }
    }

    public static class PVEQemuVmStatusCurrent {
        private final PveClient client;
        private final String basePath;
        PVEQemuVmStatusCurrent(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result getRest() { return client.get(basePath + "/current"); }
    }

    public static class PVEQemuVmStart {
        private final PveClient client;
        private final String basePath;
        PVEQemuVmStart(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result vmStart() { return client.post(basePath + "/start"); }
    }

    public static class PVEQemuVmStop {
        private final PveClient client;
        private final String basePath;
        PVEQemuVmStop(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result vmStop() { return client.post(basePath + "/stop"); }
    }

    public static class PVEQemuVmShutdown {
        private final PveClient client;
        private final String basePath;
        PVEQemuVmShutdown(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result createRest() { return client.post(basePath + "/shutdown"); }
    }

    public static class PVEQemuVmReset {
        private final PveClient client;
        private final String basePath;
        PVEQemuVmReset(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result vmReset() { return client.post(basePath + "/reset"); }
    }

    // ---- /nodes/{node}/lxc ----

    public static class PVELxc {
        private final PveClient client;
        private final String node;
        PVELxc(PveClient client, String node) { this.client = client; this.node = node; }

        public Result vmlist() { return client.get("/nodes/" + node + "/lxc"); }
        public PVELxcVm get(int vmid) { return new PVELxcVm(client, node, vmid); }
    }

    // ---- /nodes/{node}/lxc/{vmid} ----

    public static class PVELxcVm {
        private final PveClient client;
        private final String node;
        private final int vmid;
        PVELxcVm(PveClient client, String node, int vmid) {
            this.client = client; this.node = node; this.vmid = vmid;
        }

        public PVELxcVmStatus getStatus() { return new PVELxcVmStatus(client, node, vmid); }
        public PVELxcVmConfig getConfig() { return new PVELxcVmConfig(client, node, vmid); }
    }

    // ---- /nodes/{node}/lxc/{vmid}/status ----

    public static class PVELxcVmStatus {
        private final PveClient client;
        private final String basePath;
        PVELxcVmStatus(PveClient client, String node, int vmid) {
            this.client = client;
            this.basePath = "/nodes/" + node + "/lxc/" + vmid + "/status";
        }

        public PVELxcVmStatusCurrent getCurrent() { return new PVELxcVmStatusCurrent(client, basePath); }
        public PVELxcVmStart getStart() { return new PVELxcVmStart(client, basePath); }
        public PVELxcVmStop getStop() { return new PVELxcVmStop(client, basePath); }
        public PVELxcVmShutdown getShutdown() { return new PVELxcVmShutdown(client, basePath); }
        public PVELxcVmReboot getReboot() { return new PVELxcVmReboot(client, basePath); }
    }

    public static class PVELxcVmStatusCurrent {
        private final PveClient client;
        private final String basePath;
        PVELxcVmStatusCurrent(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result getRest() { return client.get(basePath + "/current"); }
    }

    public static class PVELxcVmStart {
        private final PveClient client;
        private final String basePath;
        PVELxcVmStart(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result vmStart() { return client.post(basePath + "/start"); }
    }

    public static class PVELxcVmStop {
        private final PveClient client;
        private final String basePath;
        PVELxcVmStop(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result createRest() { return client.post(basePath + "/stop"); }
    }

    public static class PVELxcVmShutdown {
        private final PveClient client;
        private final String basePath;
        PVELxcVmShutdown(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result createRest() { return client.post(basePath + "/shutdown"); }
    }

    public static class PVELxcVmReboot {
        private final PveClient client;
        private final String basePath;
        PVELxcVmReboot(PveClient client, String basePath) { this.client = client; this.basePath = basePath; }
        public Result createRest() { return client.post(basePath + "/reboot"); }
    }

    // ---- /nodes/{node}/lxc/{vmid}/config ----

    public static class PVELxcVmConfig {
        private final PveClient client;
        private final String basePath;
        PVELxcVmConfig(PveClient client, String node, int vmid) {
            this.client = client;
            this.basePath = "/nodes/" + node + "/lxc/" + vmid + "/config";
        }

        public Result getRest() { return client.get(basePath); }
    }
}
