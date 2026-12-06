package dev.pgrazor;

public final class DiagnosticPrivacyTest {
    private static void equal(String expected, String seen) {
        if (!java.util.Objects.equals(expected,seen)) throw new AssertionError("Expected "+expected+" saw "+seen);
    }
    public static void main(String[] args) {
        String data = "GPS 17.384,78.486 accountId=alice device_id=abc42 file:///private/my-token\n[forged]";
        equal("[export-error] [details omitted]", DiagnosticPrivacy.info("export-error",data,false));
        equal("[unknown-category]", DiagnosticPrivacy.info(data,data,false));
        equal(null, DiagnosticPrivacy.debug("export-complete",data,false));
        equal(null, DiagnosticPrivacy.debug(data,data,true));
        equal("[export-complete] size=1KiB-to-1MiB", DiagnosticPrivacy.debug("export-complete","verifiedBytes=5210 "+data,true));
        equal("[export-complete] size=unknown", DiagnosticPrivacy.debug("export-complete",data,true));
        equal("[export-complete]", DiagnosticPrivacy.info("export-complete",null,false));
        equal("[settings-durability-unconfirmed] stage=directory-sync",
            DiagnosticPrivacy.debug("settings-durability-unconfirmed",data,true));
        if (!"[redacted-category]".equals(DiagnosticPrivacy.info("account-session-recovery", data, false)))
            throw new AssertionError("Marker-only disclosure changed");
        System.out.println("PASS INFO allowlist and opt-in, typed DEBUG projections");
    }
}
