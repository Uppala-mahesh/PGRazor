from pathlib import Path
import subprocess
import tempfile
import unittest
from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]


class PartyPeersTests(unittest.TestCase):
    def test_grouping_and_delivery(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-party-') as work:
            subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', work,
                            str(ROOT / 'src/dev/pgrazor/PartyPeers.java'),
                            str(ROOT / 'src/dev/pgrazor/PartyInvite.java'),
                            str(ROOT / 'test/PartyPeersTest.java')], check=True, timeout=30)
            subprocess.run([str(runtime), '-cp', work, 'dev.pgrazor.PartyPeersTest'],
                           check=True, timeout=30)
