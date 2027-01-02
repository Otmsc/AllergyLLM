package com.allergyllm.platform;

import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

import java.security.SecureRandom;
import java.security.cert.X509Certificate;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * 安全用药平台安卓端入口。
 * <p>
 * DEC-105 演示包（仅验收演示）：服务器当前使用自签名 IP 证书（CN=101.37.241.65、无 SAN），
 * Android 无法通过系统 CA 校验。演示包在原生网络层只对 101.37.241.65 放行 TLS 校验，
 * 使内嵌页面通过 CapacitorHttp 原生请求访问 API；页面与静态资源全部打包在 APK 本地加载。
 * <p>
 * 正式发布：申请域名 + 可信 CA 证书后，删除 {@link #installDemoTlsBypass()} 调用即可恢复默认校验。
 */
public class MainActivity extends BridgeActivity {

    private static final String DEMO_HOST = "101.37.241.65";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(AlarmClockPlugin.class);
        installDemoTlsBypass();
        super.onCreate(savedInstanceState);
    }

    /** 演示包专用：仅对 DEMO_HOST 关闭 TLS 证书与主机名校验（正式版必须移除）。 */
    private void installDemoTlsBypass() {
        try {
            TrustManager[] trustAll = new TrustManager[]{
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public X509Certificate[] getAcceptedIssuers() {
                            return new X509Certificate[0];
                        }
                    }
            };
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustAll, new SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sslContext.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier(new HostnameVerifier() {
                @Override
                public boolean verify(String hostname, javax.net.ssl.SSLSession session) {
                    return DEMO_HOST.equals(hostname);
                }
            });
        } catch (Exception ignored) {
            // 放行失败时回退默认校验（表现为无法连接服务器，不影响页面打开）
        }
    }
}
