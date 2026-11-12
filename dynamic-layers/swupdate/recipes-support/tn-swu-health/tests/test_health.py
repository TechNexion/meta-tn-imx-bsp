# SPDX-License-Identifier: MIT
"""Run with python3 -m unittest discover -s <this directory> -v."""
import copy
import importlib.machinery
import importlib.util
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

SCRIPT = Path(__file__).resolve().parents[1] / 'files' / 'tn-swu-health'
loader = importlib.machinery.SourceFileLoader('tn_swu_health', str(SCRIPT))
spec = importlib.util.spec_from_loader(loader.name, loader)
health = importlib.util.module_from_spec(spec)
loader.exec_module(health)


class HealthTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        root = Path(self.directory.name)
        self.state = dict(upgrade_available='1', bootslot='b', bootcount='1',
                          bootlimit='3', ustate='1')
        self.config = dict(timeout_seconds=8, interval_seconds=1, stable_seconds=2,
                           command_timeout_seconds=1, required_services=[], checks=[],
                           reboot_on_failure=True)
        self.clock = 0
        self.calls = []
        self.batches = []
        self.command_failure = None
        self.disk = Path('/sys/devices/mmcblk1')
        replacements = {
            'CONFIG': root / 'health.json', 'RUNTIME': root / 'runtime',
            'read_state': lambda: dict(self.state), 'run': self.run_command,
            'partition': lambda path: (self.disk, 4 if path == '/' else 5),
            'check_storage': lambda disk: None,
        }
        for name, replacement in replacements.items():
            current = patch.object(health, name, replacement)
            current.start()
            self.addCleanup(current.stop)
        for name, replacement in [('monotonic', lambda: self.clock), ('sleep', self.sleep)]:
            current = patch.object(health.time, name, replacement)
            current.start()
            self.addCleanup(current.stop)
        self.write_config()

    def write_config(self):
        health.CONFIG.write_text(json.dumps(self.config))

    def sleep(self, seconds):
        self.clock += seconds

    def run_command(self, argv, timeout=5):
        self.calls.append(list(argv))
        if self.command_failure:
            self.command_failure(argv)
        if argv[0] == 'fw_setenv':
            batch = Path(argv[2]).read_text()
            self.batches.append(batch)
            self.state.update(dict(line.split('=', 1) for line in batch.splitlines() if '=' in line))
        return ''

    def test_success_is_one_batch_after_stable_window(self):
        health.check_health()
        self.assertEqual(self.clock, 2)
        self.assertEqual(self.batches, ['upgrade_available=0\nbootcount=0\nustate=2\n'])
        self.assertEqual(self.state['bootslot'], 'b')
        self.assertFalse((health.RUNTIME / 'trial.json').exists())
        self.assertFalse((health.RUNTIME / 'confirm.env').exists())

    def test_no_trial_does_not_write_or_require_application_config(self):
        self.state['upgrade_available'] = '0'
        health.CONFIG.unlink()
        health.check_health()
        self.assertEqual(self.calls, [])

    def test_bootcount_zero_cannot_confirm_update_before_reboot(self):
        self.state['bootcount'] = '0'
        with self.assertRaisesRegex(health.HealthError, 'counted trial'):
            health.check_health()
        self.assertEqual(self.batches, [])
        self.assertFalse((health.RUNTIME / 'trial.json').exists())

    def test_old_firmware_or_wrong_root_cannot_arm_reboot(self):
        with patch.object(health, 'partition', return_value=(self.disk, 3)):
            with self.assertRaisesRegex(health.HealthError, 'does not match'):
                health.check_health()
        health.reboot_failed_trial()
        self.assertEqual(self.calls, [])

    def test_single_slot_name_is_rejected(self):
        self.state['bootslot'] = 'singlenormal'
        with self.assertRaises(health.HealthError):
            health.check_health()
        self.assertEqual(self.calls, [])

    def test_uninstalled_transaction_cannot_confirm(self):
        self.state['ustate'] = '7'
        with self.assertRaisesRegex(health.HealthError, 'installed state'):
            health.check_health()
        self.assertEqual(self.calls, [])

    def test_data_failure_preserves_trial_then_requests_reboot(self):
        before = dict(self.state)
        with patch.object(health, 'check_storage', side_effect=OSError('read only')):
            with self.assertRaisesRegex(health.HealthError, 'timed out'):
                health.check_health()
        self.assertEqual(self.state, before)
        self.assertEqual(self.batches, [])
        health.reboot_failed_trial()
        self.assertEqual(self.calls, [['systemctl', '--no-block', 'reboot']])

    def test_reboot_can_be_disabled(self):
        self.config['reboot_on_failure'] = False
        self.write_config()
        with patch.object(health, 'check_storage', side_effect=OSError('read only')):
            with self.assertRaises(health.HealthError):
                health.check_health()
        health.reboot_failed_trial()
        self.assertEqual(self.calls, [])

    def test_unhealthy_service_resets_stability_window(self):
        self.config['required_services'] = ['application.service']
        self.write_config()
        def fail_once(argv):
            if argv[0] == 'systemctl' and self.clock == 1:
                raise health.HealthError('application starting')
        self.command_failure = fail_once
        health.check_health()
        self.assertEqual(self.clock, 4)
        self.assertEqual(len(self.batches), 1)

    def test_failed_custom_check_prevents_confirmation(self):
        self.config['checks'] = [['/usr/bin/application-health', '--ready']]
        self.write_config()
        def fail_hook(argv):
            if argv[0] == '/usr/bin/application-health':
                raise health.HealthError('application not ready')
        self.command_failure = fail_hook
        with self.assertRaises(health.HealthError):
            health.check_health()
        self.assertEqual(self.batches, [])

    def test_state_change_before_commit_prevents_write(self):
        def change_state(disk):
            self.state['bootslot'] = 'a'
        with patch.object(health, 'check_storage', side_effect=change_state):
            with self.assertRaisesRegex(health.HealthError, 'state changed'):
                health.check_health()
        health.reboot_failed_trial()
        self.assertEqual(self.calls, [])

    def test_failed_environment_write_is_not_retried_or_cleared(self):
        def fail_write(argv):
            if argv[0] == 'fw_setenv':
                raise health.HealthError('save failed')
        self.command_failure = fail_write
        with self.assertRaisesRegex(health.HealthError, 'save failed'):
            health.check_health()
        self.assertEqual(len(self.calls), 1)
        self.assertEqual(self.state['upgrade_available'], '1')
        self.assertFalse((health.RUNTIME / 'confirm.env').exists())

    def test_readback_failure_keeps_failure_marker(self):
        def no_write(argv, timeout=5):
            return ''
        with patch.object(health, 'run', side_effect=no_write):
            with self.assertRaisesRegex(health.HealthError, 'readback failed'):
                health.check_health()
        self.assertTrue((health.RUNTIME / 'trial.json').exists())

    def test_invalid_configuration_fails_without_reboot_marker(self):
        self.config['required_services'] = ['swupdate.service']
        self.write_config()
        with self.assertRaises(health.HealthError):
            health.check_health()
        self.assertFalse((health.RUNTIME / 'trial.json').exists())

    def test_retry_budget_already_exceeded_cannot_confirm(self):
        self.state['bootcount'] = '4'
        with self.assertRaises(health.HealthError):
            health.check_health()
        self.assertEqual(self.calls, [])


class CommandTests(unittest.TestCase):
    def test_command_timeout_is_a_health_failure(self):
        with patch.object(health.subprocess, 'run', side_effect=subprocess.TimeoutExpired('check', 1)):
            with self.assertRaises(health.HealthError):
                health.run(['/usr/bin/check'], timeout=1)

    def test_env_read_error_does_not_log_environment(self):
        failed = subprocess.CompletedProcess(['fw_printenv'], 1, 'secret=value', 'error')
        with patch.object(health.subprocess, 'run', return_value=failed):
            with self.assertRaises(health.HealthError) as caught:
                health.read_state()
        self.assertNotIn('secret', str(caught.exception))


if __name__ == '__main__':
    unittest.main()
