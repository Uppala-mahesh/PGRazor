# Standalone lifecycle fixture
From the repository root, run `sh fixtures/android-lifecycle/test.sh` on
Linux with Java 17+, a C compiler, and binutils. It derives ELF build IDs
from two locally compiled shared libraries through `readelf`. Package version
codes, lifecycle resources, and failures are synthetic. This is a host-side
test of the identity and lifecycle contract, not an Android runtime or ABI test.
The fixture is not linked into either application flavor.
