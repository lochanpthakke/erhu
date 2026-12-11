package com.erhu.erhu.core.network.remote.smb;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.hierynomus.msdtyp.AccessMask;
import com.hierynomus.msfscc.FileAttributes;
import com.hierynomus.mssmb2.SMB2CreateDisposition;
import com.hierynomus.mssmb2.SMB2CreateOptions;
import com.hierynomus.mssmb2.SMB2ShareAccess;
import com.hierynomus.smbj.SMBClient;
import com.hierynomus.smbj.SmbConfig;
import com.hierynomus.smbj.auth.AuthenticationContext;
import com.hierynomus.smbj.connection.Connection;
import com.hierynomus.smbj.session.Session;
import com.hierynomus.smbj.share.DiskShare;
import com.hierynomus.smbj.share.File;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class SmbTransportTest {
    private static final String DIRECTORY = "ErhuProbe";
    private static final String NAME = "音色.bin";
    private static final int RUN_LENGTH = 131071;

    @Test
    public void testApkCanLoadTheSignedSmbClient() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(PackageManager.PERMISSION_GRANTED,
                context.checkSelfPermission("android.permission.INTERNET"));
        SmbConfig config = config(false);
        assertTrue(config.isSigningRequired());
        new SMBClient(config).close();
    }

    /**
     * Opt in with runner argument smbProbe=true. Provision smb-probe.json via run-as in the test
     * package's data directory. Fields: host, share, username, password, optional domain and
     * requireEncryption. The fixture contains RUN_LENGTH copies each of ASCII A, B and C in order.
     */
    @Test
    public void signedShareListsUnicodeAndReadsAtOffsets() throws Exception {
        assumeTrue("Live SMB fixture disabled",
                "true".equals(InstrumentationRegistry.getArguments().getString("smbProbe")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Path input = context.getDataDir().toPath().resolve("smb-probe.json");
        assertTrue("Provision smb-probe.json in the private test directory", Files.isRegularFile(input));
        byte[] data;
        try {
            data = Files.readAllBytes(input);
        } finally {
            Files.delete(input);
        }
        JSONObject fixture;
        try {
            fixture = new JSONObject(new String(data, StandardCharsets.UTF_8).trim());
        } finally {
            Arrays.fill(data, (byte) 0);
        }
        if (Build.VERSION.SDK_INT >= 37) {
            assertEquals("Grant local network access to the test APK",
                    PackageManager.PERMISSION_GRANTED,
                    context.checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK"));
        }
        boolean encrypted = fixture.optBoolean("requireEncryption");
        char[] password = fixture.getString("password").toCharArray();
        fixture.remove("password");
        AuthenticationContext auth;
        try {
            auth = new AuthenticationContext(
                    fixture.getString("username"), password, fixture.optString("domain"));
        } finally {
            Arrays.fill(password, '\0');
        }
        try (SMBClient client = new SMBClient(config(encrypted));
             Connection connection = client.connect(fixture.getString("host"));
             Session session = connection.authenticate(auth);
             DiskShare share = (DiskShare) session.connectShare(fixture.getString("share"))) {
            assertFalse("Unexpected guest session", session.isGuest());
            assertTrue("Unprotected session", session.isSigningRequired() || session.shouldEncryptData());
            if (encrypted) {
                assertTrue("Encryption required by fixture", session.shouldEncryptData());
            }
            Log.i("ErhuSmbTest", "Negotiated " + connection.getNegotiatedProtocol().getDialect());
            assertTrue("Missing ErhuProbe fixture", share.list(DIRECTORY).stream()
                    .anyMatch(entry -> NAME.equals(entry.getFileName())));
            try (File file = share.openFile(DIRECTORY + "\\" + NAME,
                    EnumSet.of(AccessMask.FILE_READ_DATA, AccessMask.FILE_READ_ATTRIBUTES),
                    EnumSet.noneOf(FileAttributes.class), EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
                    SMB2CreateDisposition.FILE_OPEN, EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE))) {
                long length = 3L * RUN_LENGTH;
                assertEquals(length, file.getFileInformation().getStandardInformation().getEndOfFile());
                // Out-of-order reads and boundary crossings detect an implementation that ignores seek.
                for (long offset : new long[]{0, length - 64, length / 2, RUN_LENGTH - 17, 2L * RUN_LENGTH - 1}) {
                    assertRange(file, offset);
                }
                assertEquals("EOF", -1, file.read(new byte[1], length));
            }
        }
    }

    private static SmbConfig config(boolean encrypted) {
        return SmbConfig.builder().withSigningRequired(true).withEncryptData(encrypted)
                .withTimeout(10, TimeUnit.SECONDS).withSoTimeout(15, TimeUnit.SECONDS).build();
    }

    private static void assertRange(File file, long position) {
        byte[] actual = new byte[64];
        int filled = 0;
        while (filled < actual.length) {
            int count = file.read(actual, position + filled, filled, actual.length - filled);
            assertTrue("Premature end of range at " + (position + filled), count > 0);
            filled += count;
        }
        byte[] expected = new byte[actual.length];
        for (int i = 0; i < expected.length; i++) {
            expected[i] = (byte) ('A' + (position + i) / RUN_LENGTH);
        }
        assertArrayEquals("Wrong bytes at " + position, expected, actual);
    }
}
