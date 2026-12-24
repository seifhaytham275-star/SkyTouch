import unittest

from core.command_router import LocalCommand, route


class CommandRouterTests(unittest.TestCase):
    def test_open_app(self):
        self.assertEqual(route("Open Notepad"), LocalCommand("open_app", "Notepad"))

    def test_compound_request_is_not_misread_as_app_name(self):
        self.assertIsNone(route("Open Chrome and search for weather"))

    def test_navigation_aliases(self):
        self.assertEqual(route("HOME"), LocalCommand("hotkey", "win+d"))
        self.assertEqual(route("scroll down"), LocalCommand("scroll", "down"))

    def test_empty_input(self):
        self.assertIsNone(route("   "))


if __name__ == "__main__":
    unittest.main()
