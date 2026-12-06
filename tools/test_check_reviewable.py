"""Regression tests for the strict local-review gate."""
from io import StringIO
from pathlib import Path
import tempfile
import unittest

from check_reviewable import Check, main


class StrictReviewGateTests(unittest.TestCase):
    def run_fixture(self, content, minimum=1):
        report = StringIO()
        filename = self._testMethodName + '_review_gate_fixture.py'
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            if content is not None:
                (root / filename).write_text(content, encoding='utf-8')
            status = main(root=root, checks=(Check('synthetic', filename, minimum),), stream=report)
        return status, report.getvalue()

    def test_pass_returns_zero(self):
        status, output = self.run_fixture(
            'import unittest\nclass T(unittest.TestCase):\n def test_gate(self): pass\n')
        self.assertEqual(status, 0, output)

    def test_failure_returns_nonzero(self):
        status, output = self.run_fixture(
            'import unittest\nclass T(unittest.TestCase):\n def test_gate(self): self.fail("deliberate")\n')
        self.assertNotEqual(status, 0)
        self.assertIn('deliberate', output)

    def test_missing_suite_returns_nonzero(self):
        status, output = self.run_fixture(None)
        self.assertNotEqual(status, 0)
        self.assertIn('required test file is missing', output)

    def test_skip_returns_nonzero(self):
        status, output = self.run_fixture(
            'import unittest\nclass T(unittest.TestCase):\n def test_gate(self): self.skipTest("deliberate")\n')
        self.assertNotEqual(status, 0)
        self.assertIn('1 skipped', output)

    def test_too_few_tests_returns_nonzero(self):
        status, output = self.run_fixture(
            'import unittest\nclass T(unittest.TestCase):\n def test_gate(self): pass\n', minimum=2)
        self.assertNotEqual(status, 0)
        self.assertIn('expected at least 2', output)
