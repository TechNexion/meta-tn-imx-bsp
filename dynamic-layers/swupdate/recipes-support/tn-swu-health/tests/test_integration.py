# SPDX-License-Identifier: MIT
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from test_health import health

LAYER = next(parent for parent in Path(__file__).resolve().parents
             if parent.name == 'meta-tn-imx-bsp')
FW_SCRIPT = LAYER / 'recipes-bsp/tn-u-boot-fw-env/tn-u-boot-fw-env/tn-u-boot-fw-env-ab.sh'
ARGS_SCRIPT = LAYER / 'dynamic-layers/swupdate/recipes-support/swupdate/swupdate/09-swupdate-args-ab'


def executable(path, body):
    path.write_text('#!/bin/sh\n' + body + '\n')
    path.chmod(0o755)


class StorageTests(unittest.TestCase):
    def test_data_must_be_a_mount(self):
        with patch.object(health.os.path, 'ismount', return_value=False):
            with self.assertRaisesRegex(health.HealthError, 'separate mount'):
                health.check_storage(Path('/disk'))

    def test_data_must_be_p5_on_same_disk(self):
        with patch.object(health.os.path, 'ismount', return_value=True):
            for disk, number in [(Path('/other'), 5), (Path('/disk'), 4)]:
                with patch.object(health, 'partition', return_value=(disk, number)):
                    with self.assertRaisesRegex(health.HealthError, 'not p5'):
                        health.check_storage(Path('/disk'))

    def test_write_probe_fsyncs_and_cleans_up_even_on_error(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            with patch.object(health.os.path, 'ismount', return_value=True), \
                 patch.object(health, 'partition', return_value=(Path('/disk'), 5)), \
                 patch.object(health, 'Path', side_effect=lambda name: path if name == '/data' else Path(name)):
                health.check_storage(Path('/disk'))
                self.assertEqual(list(path.iterdir()), [])
                with patch.object(health.os, 'fsync', side_effect=OSError('I/O error')):
                    with self.assertRaises(OSError):
                        health.check_storage(Path('/disk'))
                self.assertEqual(list(path.iterdir()), [])


class EnvironmentSetupTests(unittest.TestCase):
    def run_setup(self, contents, disk='mmcblk1'):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            block = root / 'sys' / disk / (disk + 'p4')
            block.mkdir(parents=True)
            (block / 'partition').write_text('4\n')
            binaries = root / 'bin'; binaries.mkdir()
            executable(binaries / 'findmnt', "printf '179:12\\n'")
            executable(binaries / 'readlink', "printf '%s\\n' '" + str(block) + "'")
            config = root / 'fw_env.config'; config.write_text(contents)
            script = root / 'setup.sh'
            script.write_text(FW_SCRIPT.read_text().replace('/etc/fw_env.config', str(config)))
            env = dict(os.environ, PATH=str(binaries) + ':' + os.environ['PATH'])
            result = subprocess.run(['sh', str(script)], capture_output=True, text=True, env=env)
            return result.returncode, config.read_text()

    def test_partuuid_boot_maps_both_environment_copies_without_changing_offsets(self):
        original = '# env\n/dev/mmcblk0 0x700000 0x4000\n/dev/mmcblk0 0x704000 0x4000\n'
        code, updated = self.run_setup(original)
        self.assertEqual(code, 0)
        self.assertEqual(updated, original.replace('mmcblk0', 'mmcblk1'))

    def test_emmc_hardware_partition_suffix_is_preserved(self):
        code, updated = self.run_setup('/dev/mmcblk0boot0 0x700000 0x4000\n')
        self.assertEqual(code, 0)
        self.assertEqual(updated, '/dev/mmcblk1boot0 0x700000 0x4000\n')

    def test_unknown_environment_device_is_not_rewritten(self):
        original = '/dev/mtd0 0x700000 0x4000\n'
        code, updated = self.run_setup(original)
        self.assertNotEqual(code, 0)
        self.assertEqual(updated, original)

    def test_unsupported_root_disk_is_not_rewritten(self):
        original = '/dev/mmcblk0 0x700000 0x4000\n'
        code, updated = self.run_setup(original, disk='nvme0n1')
        self.assertNotEqual(code, 0)
        self.assertEqual(updated, original)

    def test_empty_config_is_rejected(self):
        code, updated = self.run_setup('# no entries\n')
        self.assertNotEqual(code, 0)
        self.assertEqual(updated, '# no entries\n')


class ReportingTests(unittest.TestCase):
    def mock_boot(self, root, partition=3, slot='a', state='0', disk='mmcblk0'):
        block = root / 'sys' / disk / (disk + 'p' + str(partition))
        block.mkdir(parents=True, exist_ok=True)
        (block / 'partition').write_text(str(partition))
        executable(root / 'findmnt', "printf '179:3\\n'")
        executable(root / 'readlink', 'printf "%s\\n" "' + str(block) + '"')
        executable(root / 'fw_printenv',
                   'case "$2" in bootslot) printf "%s\\n" "' + slot +
                   '";; ustate) printf "%s\\n" "' + state + '";; *) exit 1;; esac')

    def test_normal_boot_launcher_enables_suricatta_without_result_report(self):
        launcher = LAYER.parent / 'meta-swupdate/recipes-support/swupdate/swupdate/swupdate.sh'
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            conf = root / 'swupdate/conf.d'
            conf.mkdir(parents=True)
            (conf / '09-swupdate-args').write_text(ARGS_SCRIPT.read_text())
            self.mock_boot(root)
            executable(root / 'capture', 'printf "<%s>\\n" "$@"')
            script = root / 'launcher.sh'
            script.write_text(launcher.read_text()
                              .replace('@LIBDIR@', str(root))
                              .replace('/etc/swupdate/conf.d', str(root / 'etc'))
                              .replace('/usr/bin/swupdate', str(root / 'capture')))
            env = dict(os.environ, PATH=str(root) + ':' + os.environ['PATH'],
                       SWUPDATE_EXTRA_ARGS='')
            result = subprocess.run(['sh', str(script)], capture_output=True, text=True, env=env)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertEqual(result.stdout, '<-v>\n<-e>\n<stable,copy2>\n<-u>\n< >\n')

    def test_inactive_slot_selection_and_invalid_boot_rejection(self):
        for partition, slot, disk, expected in [
                (3, 'a', 'mmcblk0', 'copy2'),
                (4, 'b', 'mmcblk1', 'copy1'),
                (3, 'b', 'mmcblk0', None),
                (4, 'a', 'mmcblk0', None),
                (5, 'a', 'mmcblk0', None),
                (3, '', 'mmcblk0', None),
                (3, 'a', 'nvme0n1', None)]:
            with self.subTest(partition=partition, slot=slot, disk=disk), \
                    tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                self.mock_boot(root, partition, slot, disk=disk)
                env = dict(os.environ, PATH=str(root) + ':' + os.environ['PATH'])
                result = subprocess.run(
                    ['sh', '-c', 'SWUPDATE_ARGS=-v; . "$1"; printf "%s" "$SWUPDATE_ARGS"',
                     'check', str(ARGS_SCRIPT)], capture_output=True, text=True, env=env)
                if expected:
                    self.assertEqual(result.returncode, 0, result.stderr)
                    self.assertEqual(result.stdout, '-v -e stable,' + expected)
                else:
                    self.assertNotEqual(result.returncode, 0)

    def test_only_verified_success_or_rollback_is_reported_without_env_writes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            marker = root / 'unexpected-write'
            executable(root / 'fw_setenv', 'touch ' + str(marker))
            env = dict(os.environ, PATH=str(root) + ':' + os.environ['PATH'])
            for state, expected in [('1', ' '), ('2', '-c 2'), ('3', '-c 3'), ('0', ' ')]:
                self.mock_boot(root, state=state)
                result = subprocess.run(['sh', '-c', '. "$1"; printf "%s" "$SWUPDATE_SURICATTA_ARGS"',
                                         'check', str(ARGS_SCRIPT)], capture_output=True, text=True, env=env)
                self.assertEqual(result.returncode, 0)
                self.assertEqual(result.stdout, expected)
            self.assertFalse(marker.exists())


if __name__ == '__main__':
    unittest.main()
