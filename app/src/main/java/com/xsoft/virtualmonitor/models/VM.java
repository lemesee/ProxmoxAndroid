/**
 * QEMU 虚拟机数据模型
 *
 * @author wei
 */
package com.xsoft.virtualmonitor.models;

import java.io.Serializable;

public class VM implements Serializable {

    public String ID;
    public String name;
    public String status;
    public int uptime;
    public int cpus;
    public long maxMem;
    public long maxDisk;
    public int image;
    public long currentMem;
    public double cpuLoad;
    public long netin;
    public long netout;
    public long diskread;
    public long diskwrite;

    public VM(String ID, String name, String status, int uptime, int cpus, long maxMem, long maxDisk, int image, long currentMem, double cpuLoad, long netin, long netout, long diskread, long diskwrite) {
        this.ID = ID;
        this.name = name;
        this.status = status;
        this.uptime = uptime;
        this.cpus = cpus;
        this.maxMem = maxMem;
        this.maxDisk = maxDisk;
        this.image = image;
        this.currentMem = currentMem;
        this.cpuLoad = cpuLoad;
        this.netin = netin;
        this.netout = netout;
        this.diskread = diskread;
        this.diskwrite = diskwrite;
    }

    @Override
    public String toString() {
        return "ID: " + ID + " name: " + name + " status: " + status;
    }
}
