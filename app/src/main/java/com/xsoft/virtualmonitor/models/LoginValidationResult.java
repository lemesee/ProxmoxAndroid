/**
 * 登录验证结果，包含状态码和已认证的 PveClient
 *
 * @author wei
 */
package com.xsoft.virtualmonitor.models;

import com.xsoft.pve.PveClient;

public class LoginValidationResult {
    public int loginCode;
    public PveClient client;
    public String errorMessage;

    public LoginValidationResult(int loginCode, PveClient client) {
        this.loginCode = loginCode;
        this.client = client;
    }

    public LoginValidationResult() {
    }
}
