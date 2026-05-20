/**
 * 登录界面，验证用户凭据并连接 Proxmox VE 服务器
 *
 * @author wei
 */
package com.xsoft.virtualmonitor;

import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import static android.view.View.VISIBLE;
import static com.xsoft.virtualmonitor.Constants.*;

import org.json.JSONException;
import org.json.JSONObject;

import com.xsoft.pve.PveClient;
import com.xsoft.pve.Result;

import com.xsoft.virtualmonitor.models.LoginValidationResult;

import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class MainActivity extends AppCompatActivity {

    private EditText etIP;
    private EditText etPort;
    private EditText etUser;
    private EditText etPass;
    private Button login_btn;
    private ProgressBar progressBar;
    private TextView tvLogin;
    private TextView tvServerVersion;
    private TextView tvError;
    private String versiune;
    PveClient client;

    LoginValidationResult loginResult;
    private static final String PREFS_NAME = "pve_login";
    private static final String KEY_ALIAS = "pve_enc_key";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etIP = findViewById(R.id.etIP);
        etPort = findViewById(R.id.etPort);
        etUser = findViewById(R.id.etUser);
        etPass = findViewById(R.id.etPass);
        login_btn = findViewById(R.id.btnLogin);
        progressBar = findViewById(R.id.loginProgress);
        tvLogin = findViewById(R.id.tvLogin);
        tvLogin.setVisibility(View.INVISIBLE);
        tvServerVersion = findViewById(R.id.tvServerVersion);

        PveClient cl = new PveClient("dummy_IP", 8006);
        loginResult = new LoginValidationResult(-1, cl);

        // Load saved credentials
        SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String savedUser = sp.getString("username", "");
        String savedIP = sp.getString("IP", "");
        String savedPort = sp.getString("port", "");
        String savedPass = decryptPassword(sp.getString("password", ""));

        if (!savedUser.isEmpty()) etUser.setText(savedUser);
        if (!savedIP.isEmpty()) etIP.setText(savedIP);
        if (!savedPort.isEmpty()) etPort.setText(savedPort);
        if (!savedPass.isEmpty()) etPass.setText(savedPass);

        login_btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                performLogin();
            }
        });

        // Auto-login if all credentials saved
        if (!savedUser.isEmpty() && !savedIP.isEmpty() && !savedPass.isEmpty()) {
            login_btn.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    performLogin();
                }
            }, 500);
        }
    }

    private void performLogin() {
        String inputIP = etIP.getText().toString().trim();
        String portStr = etPort.getText().toString().trim();
        String inputName = etUser.getText().toString().trim();
        String inputPassword = etPass.getText().toString();

        if (inputIP.isEmpty() || inputName.isEmpty() || inputPassword.isEmpty()) {
            Toast.makeText(MainActivity.this, "请填写所有字段", Toast.LENGTH_SHORT).show();
            return;
        }

        if (portStr.isEmpty()) portStr = "8006";
        final String finalPortStr = portStr;
        int inputPort;
        try {
            inputPort = Integer.parseInt(finalPortStr);
        } catch (NumberFormatException e) {
            Toast.makeText(MainActivity.this, "端口号格式不正确", Toast.LENGTH_SHORT).show();
            return;
        }

        progressBar.setVisibility(VISIBLE);
        tvLogin.setVisibility(VISIBLE);
        login_btn.setEnabled(false);

        new Thread(() -> {
            try {
                LoginValidationResult result = validate(inputName, inputPassword, inputIP, inputPort);

                if (isFinishing() || isDestroyed()) return;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    progressBar.setVisibility(View.INVISIBLE);
                    tvLogin.setVisibility(View.INVISIBLE);
                    login_btn.setEnabled(true);

                    switch (result.loginCode) {
                        case LOGIN_OK:
                            Toast.makeText(MainActivity.this, "登录成功", Toast.LENGTH_SHORT).show();

                            // Save all credentials
                            SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
                            editor.putString("username", inputName);
                            editor.putString("IP", inputIP);
                            editor.putString("port", finalPortStr);
                            editor.putString("password", encryptPassword(inputPassword));
                            editor.apply();

                            tvServerVersion.setText(versiune);

                            Intent intent = new Intent(MainActivity.this, HomeActivity.class);
                            final Bundle bundle = new Bundle();
                            bundle.putBinder("object_value", new ObjectWrapperForBinder(result.client));
                            intent.putExtras(bundle);
                            startActivity(intent);
                            break;

                        case WRONG_CREDENTIALS:
                            Toast.makeText(MainActivity.this, "用户名或密码错误", Toast.LENGTH_LONG).show();
                            setRedBorder(etUser);
                            setRedBorder(etPass);
                            break;

                        case WRONG_NODE:
                            Toast.makeText(MainActivity.this, "无法连接到服务器，请检查 IP 和端口", Toast.LENGTH_LONG).show();
                            setRedBorder(etIP);
                            setRedBorder(etPort);
                            break;

                        case UNKNOWN_ERROR:
                        default:
                            String errMsg = result.errorMessage != null ? result.errorMessage : "未知错误";
                            Toast.makeText(MainActivity.this, "登录失败：" + errMsg, Toast.LENGTH_LONG).show();
                            Log.e("MainActivity", "Login failed: code=" + result.loginCode + " msg=" + errMsg);
                            break;
                    }
                });

            } catch (Exception ex) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.INVISIBLE);
                    tvLogin.setVisibility(View.INVISIBLE);
                    login_btn.setEnabled(true);
                    Toast.makeText(MainActivity.this, "登录异常：" + ex.getMessage(), Toast.LENGTH_LONG).show();
                    Log.e("MainActivity", "Login exception", ex);
                });
            }
        }).start();
    }

    private void setRedBorder(EditText et) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor("#00ffffff"));
        gd.setStroke(2, Color.RED);
        et.setBackground(gd);
    }

    private LoginValidationResult validate(String name, String password, String IP, int port) {
        LoginValidationResult result = new LoginValidationResult();
        result.client = new PveClient(IP, port);
        try {
            Result apiResult = result.client.login(name, password);
            if (apiResult.isSuccessStatusCode()) {
                Log.d("MainActivity", "Login Successful");
                try {
                    String serverReply = String.valueOf(result.client.getVersion().version().getResponse().get("data"));
                    JSONObject replyJsonObject = new JSONObject(serverReply);
                    this.versiune = replyJsonObject.optString("version", "");
                } catch (Exception e) {
                    this.versiune = "";
                }
                result.loginCode = LOGIN_OK;
                return result;
            } else {
                int code = apiResult.getStatusCode();
                Log.d("MainActivity", "Login failed, status=" + code + " reason=" + apiResult.getReasonPhrase());
                if (code == 401 || code == 403) {
                    result.loginCode = WRONG_CREDENTIALS;
                    result.errorMessage = "认证失败（" + code + "）";
                } else if (code == 408) {
                    result.loginCode = WRONG_NODE;
                    result.errorMessage = "连接超时";
                } else {
                    result.loginCode = UNKNOWN_ERROR;
                    String lastError = result.client.getLastError();
                    result.errorMessage = lastError != null ? lastError :
                            (apiResult.getReasonPhrase() != null && !apiResult.getReasonPhrase().isEmpty()
                                    ? apiResult.getReasonPhrase() : "HTTP " + code);
                }
                return result;
            }
        } catch (Exception e) {
            Log.e("MainActivity", "Login exception", e);
            result.loginCode = UNKNOWN_ERROR;
            result.errorMessage = e.getClass().getSimpleName() + ": " + e.getMessage();
            return result;
        }
    }

    // Simple AES encryption for password storage
    private static final String AES_KEY = "PveMonitor2024Key";

    private String encryptPassword(String password) {
        try {
            SecretKey key = new SecretKeySpec(AES_KEY.getBytes("UTF-8"), "AES");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] encrypted = cipher.doFinal(password.getBytes("UTF-8"));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return Base64.encodeToString(combined, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private String decryptPassword(String encrypted) {
        if (encrypted == null || encrypted.isEmpty()) return "";
        try {
            SecretKey key = new SecretKeySpec(AES_KEY.getBytes("UTF-8"), "AES");
            byte[] combined = Base64.decode(encrypted, Base64.NO_WRAP);
            if (combined.length < 12) return "";
            byte[] iv = new byte[12];
            byte[] cipherText = new byte[combined.length - 12];
            System.arraycopy(combined, 0, iv, 0, 12);
            System.arraycopy(combined, 12, cipherText, 0, cipherText.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            GCMParameterSpec spec = new GCMParameterSpec(128, iv);
            cipher.init(Cipher.DECRYPT_MODE, key, spec);
            byte[] decrypted = cipher.doFinal(cipherText);
            return new String(decrypted, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }
}
