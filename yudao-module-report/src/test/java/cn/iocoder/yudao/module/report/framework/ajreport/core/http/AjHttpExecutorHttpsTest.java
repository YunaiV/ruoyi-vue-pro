package cn.iocoder.yudao.module.report.framework.ajreport.core.http;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SOURCE_CONNECTION_FAILED;
import static cn.iocoder.yudao.module.report.framework.ajreport.AjTestSupport.assertCode;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjHttpExecutor} 访问自签名证书 HTTPS 的单元测试类
 *
 * 证书在测试时用当前 JDK 的 keytool 生成，主机名故意与访问地址 127.0.0.1 不一致。
 * 不并入 AjHttpExecutorTest：每个用例要先起 keytool 子进程生成证书、再起本地 HttpsServer，放进去会让那边的 HTTP 用例都带上这套环境
 *
 * @author 芋道源码
 */
public class AjHttpExecutorHttpsTest {

    private static final char[] STORE_PASSWORD = "aj-test-only".toCharArray();

    @TempDir
    Path tempDir;

    private HttpsServer server;
    private String base;
    private final AtomicInteger hits = new AtomicInteger();
    private AjHttpExecutor executor;

    @BeforeEach
    public void setUp() throws Exception {
        Path keystore = tempDir.resolve("self-signed.p12");
        String keytool = System.getProperty("java.home") + File.separator + "bin" + File.separator + "keytool";
        List<String> command = Arrays.asList(keytool, "-genkeypair", "-alias", "aj", "-keyalg", "RSA", "-keysize", "2048",
                "-dname", "CN=aj-self-signed.invalid", "-validity", "2", "-storetype", "PKCS12",
                "-keystore", keystore.toString(), "-storepass", new String(STORE_PASSWORD), "-keypass", new String(STORE_PASSWORD));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "keytool 超时");
        assertEquals(0, process.exitValue(), "keytool 生成证书失败");

        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(keystore)) {
            store.load(in, STORE_PASSWORD);
        }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(store, STORE_PASSWORD);
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(kmf.getKeyManagers(), null, null);

        server = HttpsServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(sslContext));
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            byte[] body = "secure-ok".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/plain");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
            exchange.close();
        });
        server.start();
        base = "https://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    public void tearDown() {
        if (executor != null) {
            executor.destroy();
        }
        server.stop(0);
    }

    @Test
    public void testSelfSigned_trustedByDefault() {
        // 同源 HttpClientConfig：信任所有证书、不校验主机名
        AjReportProperties properties = new AjReportProperties();
        assertTrue(properties.getHttp().isTrustAllSsl());
        executor = new AjHttpExecutor(properties);

        assertEquals("secure-ok", executor.execute(base + "/x", "GET", null, null, String.class)); // text/plain 按字符串读取
        assertEquals("secure-ok", executor.execute(base + "/y", "POST", null, "x", String.class));
        assertEquals(2, hits.get());
    }

    @Test
    public void testSelfSigned_rejectedWhenTrustAllDisabled() {
        AjReportProperties properties = new AjReportProperties();
        properties.getHttp().setTrustAllSsl(false);
        executor = new AjHttpExecutor(properties);

        // 证书不受信任：SSL 握手失败，不重试，请求不会到达服务端
        ServiceException ex = assertCode(() -> executor.execute(base + "/x", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertNotNull(ex.getMessage());
        assertEquals(0, hits.get());
    }

}
