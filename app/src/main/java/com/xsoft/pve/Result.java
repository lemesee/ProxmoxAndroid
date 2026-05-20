/**
 * Proxmox VE API 响应结果包装类
 *
 * @author wei
 */
package com.xsoft.pve;

import org.json.JSONObject;

/**
 * Proxmox VE API 响应结果包装
 */
public class Result {

    private final int statusCode;
    private final String reasonPhrase;
    private final JSONObject response;
    private final boolean success;

    public Result(int statusCode, String reasonPhrase, JSONObject response) {
        this.statusCode = statusCode;
        this.reasonPhrase = reasonPhrase;
        this.response = response;
        this.success = statusCode >= 200 && statusCode < 300;
    }

    public Result(int statusCode, String reasonPhrase) {
        this(statusCode, reasonPhrase, null);
    }

    public JSONObject getResponse() {
        return response;
    }

    public boolean isSuccessStatusCode() {
        return success;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getReasonPhrase() {
        return reasonPhrase;
    }
}
