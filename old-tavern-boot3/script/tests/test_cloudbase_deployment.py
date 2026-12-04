"""离线验证云端配置及启动门禁，不连接数据库、Redis 或微信。"""
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

import yaml

ROOT = Path(__file__).resolve().parents[2]
DEPLOY = ROOT / "script" / "cloudbase"
CONFIG_TEXT = (DEPLOY / "application.yaml").read_text(encoding="utf-8")
REQUIRED = set(re.findall(r"\$\{([A-Z][A-Z0-9_]*)\}", CONFIG_TEXT))


class UniqueKeysLoader(yaml.SafeLoader):
    pass


def unique_mapping(loader, node):
    result = {}
    for key_node, value_node in node.value:
        key = loader.construct_object(key_node)
        if key in result:
            raise ValueError(f"重复配置项：{key}")
        result[key] = loader.construct_object(value_node)
    return result


UniqueKeysLoader.add_constructor(
    yaml.resolver.BaseResolver.DEFAULT_MAPPING_TAG, unique_mapping
)


class CloudBaseDeploymentTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.config = yaml.load(CONFIG_TEXT, Loader=UniqueKeysLoader)
        cls.shell = shutil.which("sh")
        if not cls.shell:
            raise RuntimeError("需要 POSIX sh；Windows 可使用 Git for Windows 的 sh。")

    def launch(self, overrides=None, args=()):
        # 通过假的 JVM 检查最终参数，测试不会启动 Spring 或调用外部服务。
        env = {
            key: value for key, value in os.environ.items()
            if key in ("PATH", "Path", "SystemRoot", "TEMP", "TMP", "COMSPEC")
        }
        env.update({name: "test-only-value" for name in REQUIRED})
        env.update({
            "SPRING_PROFILES_ACTIVE": "prod",
            "MYSQL_JDBC_URL": "jdbc:mysql://db.example.invalid/drink_test",
            "BACKEND_PUBLIC_URL": "https://api.example.invalid",
            "ADMIN_UI_URL": "https://admin.example.invalid",
            "H5_PUBLIC_URL": "https://h5.example.invalid",
        })
        for key, value in (overrides or {}).items():
            if value is None:
                env.pop(key, None)
            else:
                env[key] = value
        with tempfile.TemporaryDirectory() as directory:
            fake_java = Path(directory) / "java"
            fake_java.write_text("#!/bin/sh\nprintf '%s\\n' JVM_STARTED \"$@\"\n", encoding="utf-8")
            fake_java.chmod(0o755)
            # 使用 shell 参数传路径，避免空格或驱动器盘符破坏 PATH。
            command = (
                'testbin=$1; if command -v cygpath >/dev/null 2>&1; then '
                'testbin=$(cygpath -u "$testbin"); fi; '
                'export PATH="$testbin:$PATH"; shift; exec sh "$@"'
            )
            return subprocess.run(
                [self.shell, "-c", command, "cloudbase-test", directory,
                 (DEPLOY / "entrypoint.sh").as_posix(), *args],
                env=env, capture_output=True, encoding="utf-8", timeout=15
            )

    def test_missing_required_values_stop_before_java_without_leaking_secrets(self):
        for name in sorted(REQUIRED):
            with self.subTest(name=name):
                result = self.launch({name: None, "MYSQL_PASSWORD": "DO_NOT_LOG_SECRET"}
                              if name != "MYSQL_PASSWORD" else {name: None})
                self.assertNotEqual(result.returncode, 0)
                self.assertIn(name, result.stderr)
                self.assertNotIn("JVM_STARTED", result.stdout)
                self.assertNotIn("DO_NOT_LOG_SECRET", result.stdout + result.stderr)

    def test_rejects_local_profiles_and_argument_overrides(self):
        for profile in (None, "", "local", "prod,local"):
            with self.subTest(profile=profile):
                self.assertNotEqual(self.launch({"SPRING_PROFILES_ACTIVE": profile}).returncode, 0)
        self.assertNotEqual(self.launch(args=("--spring.profiles.active=local",)).returncode, 0)

    def test_requires_https_mysql_and_valid_port(self):
        for override in (
            {"ADMIN_UI_URL": "http://admin.example.invalid"},
            {"MYSQL_JDBC_URL": "jdbc:postgresql://db.example.invalid/test"},
            {"PORT": "0"}, {"PORT": "65536"}, {"PORT": "abc"},
        ):
            with self.subTest(override=override):
                self.assertNotEqual(self.launch(override).returncode, 0)

    def test_valid_config_uses_platform_port_and_fixed_release_scope(self):
        for overrides, port in (({}, "48081"), ({"PORT": "8080"}, "8080")):
            with self.subTest(port=port):
                result = self.launch(overrides)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertIn("JVM_STARTED", result.stdout)
                self.assertIn(f"--server.port={port}", result.stdout)
                self.assertIn("--spring.profiles.active=prod", result.stdout)
                self.assertIn("--spring.config.location=file:/app/config/application.yaml", result.stdout)
                self.assertIn("--yshop.security.mock-enable=false", result.stdout)
                self.assertIn("--yshop.trade.order.online-payment-enabled=false", result.stdout)
                self.assertNotIn("test-only-value", result.stdout)

    def test_production_config_has_no_development_dependencies(self):
        config = self.config
        self.assertFalse(config["yshop"]["security"]["mock-enable"])
        self.assertFalse(config["yshop"]["demo"])
        self.assertFalse(config["yshop"]["trade"]["order"]["online-payment-enabled"])
        self.assertEqual(config["yshop"]["websocket"]["sender-type"], "redis")
        self.assertFalse(config["spring"]["datasource"]["druid"]["stat-view-servlet"]["enabled"])
        self.assertEqual(config["management"]["endpoints"]["web"]["exposure"]["include"], "health")
        self.assertEqual(config["management"]["endpoint"]["health"]["show-details"], "never")
        self.assertFalse(config["yshop"]["backup"]["auto-enabled"])
        self.assertFalse(config["yshop"]["backup"]["restore-enabled"])
        self.assertEqual(config["spring"]["quartz"]["jdbc"]["initialize-schema"], "never")
        for forbidden in ("127.0.0.1", "localhost", "yixiang.co", "application-local", "application-dev"):
            self.assertNotIn(forbidden, "\n".join(
                line for line in CONFIG_TEXT.splitlines() if not line.lstrip().startswith("#")
            ))
        ET.parse(DEPLOY / "logback.xml")
        self.assertNotIn("FileAppender", (DEPLOY / "logback.xml").read_text(encoding="utf-8"))

    def test_template_lists_all_required_variables_without_credentials(self):
        example = dict(
            line.split("=", 1) for line in
            (DEPLOY / "environment.env.example").read_text(encoding="utf-8").splitlines()
            if line and not line.startswith("#")
        )
        self.assertTrue(REQUIRED <= example.keys())
        for name in REQUIRED:
            self.assertEqual(example[name], "", name)


if __name__ == "__main__":
    unittest.main()
