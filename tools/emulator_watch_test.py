#!/usr/bin/env python3
"""Tests of emulator_watch.py with answers made up here: nothing is asked of anybody. Run: python tools/emulator_watch_test.py"""
import http.client, importlib.util, io, json, os, re, unittest, urllib.error, urllib.request
from unittest import mock

HERE = os.path.dirname(os.path.abspath(__file__))


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


watch = load("emulator_watch", os.path.join(HERE, "emulator_watch.py"))
packs = load("emulator_list", os.path.join(HERE, "..", "android", "qa", "emulator-list.py"))


def release(tag, day, notes="", **more):
    return {"tag_name": tag, "name": tag, "published_at": f"2030-01-{day:02}T10:00:00Z", "html_url": "https://bad.test/elsewhere", "body": notes, **more}


def one(tested, *answers, tag=None, source=None, plays=("nds",)):
    """What comes of one emulator whose source answers with these pages; RomM has nothing new."""
    build = {"name": "Some DS", "tested": tested if isinstance(tested, list) else [tested], "releases": source or {"github": "some/ds"}}
    if tag:
        build["tag"] = tag
    asked = []

    def ask(address):
        asked.append(address)
        if "rommapp/romm" in address:
            return [release("5.5.2", 1)]
        answer = answers[min(len([a for a in asked if "romm" not in a]), len(answers)) - 1]
        if isinstance(answer, Exception):
            raise answer
        return answer

    result = watch.watch({"emulators": [{"id": "some", "plays": list(plays), "builds": [build]}]}, "5.5.2", ask)
    result["asked"] = asked
    return result


class Newer(unittest.TestCase):
    def test_a_newer_release_is_said_with_its_date_address_and_notes(self):
        result = one("1.2.4", [release("v1.2.10", 9, "# Hello\n\nSaves move to a new folder.\nFaster."), release("v1.2.6", 5, "Save states are smaller."), release("v1.2.4", 1)], tag="v1.2.4")
        find = result["newer"][0]
        self.assertEqual(("v1.2.10", "2030-01-09", "https://github.com/some/ds/releases/tag/v1.2.10"), (find["release"]["tag"], find["release"]["date"], find["release"]["url"]))
        self.assertEqual(["v1.2.6"], find["between"])
        self.assertEqual("https://github.com/some/ds/compare/v1.2.4...v1.2.10", find["changes"])
        self.assertIn(find["changes"], find["issue"]["body"])
        self.assertEqual(["v1.2.10: Saves move to a new folder.", "v1.2.6: Save states are smaller."], find["saves"])
        self.assertEqual(watch.NEWER, watch.code(result))
        for part in ("v1.2.10", "2030-01-09", "https://github.com/some/ds/releases/tag/v1.2.10", "# Hello", "Tested with 1.2.4"):
            self.assertIn(part, watch.said(result))

    def test_nothing_newer_says_so(self):
        result = one(["1.0", "1.1"], [release("1.1", 5), release("1.0", 1)])
        self.assertEqual(([], 0), (result["newer"], watch.code(result)))
        self.assertIn("Some DS: 1.1 is the newest", watch.said(result))

    def test_an_older_line_that_is_still_mended_is_not_newer(self):
        self.assertEqual([], one("2.0", [release("1.9.9", 20), release("2.0", 5)])["newer"])

    def test_numbers_are_numbers_and_not_letters(self):
        self.assertEqual("1.10", one("1.9", [release("1.10", 9), release("1.9", 5)])["newer"][0]["release"]["tag"])
        self.assertEqual([], one("1.10", [release("1.10", 9), release("1.9", 5)])["newer"])
        self.assertEqual([], one("2.0", [release("2.0.0", 9)])["newer"])

    def test_the_same_number_published_again_is_newer(self):
        listed = [release("v0.2.3-2", 9), release("v0.2.3-1", 5)]
        self.assertEqual("v0.2.3-2", one("0.2.3", listed, tag="v0.2.3-1")["newer"][0]["release"]["tag"])
        self.assertEqual([], one("0.2.3", listed, tag="v0.2.3-2")["newer"])

    def test_a_version_that_does_not_sort_by_numbers_goes_by_its_day(self):
        listed = [release("097eb754f", 26), release("turnip-v53", 28), release("333d9c782", 10), release("1234567ab", 2)]
        source = {"github": "some/ds", "only": "[0-9a-f]{9}"}
        self.assertEqual("097eb754f", one("333d9c782", listed, source=source)["newer"][0]["release"]["tag"])
        self.assertEqual([], one("097eb754f", listed, source=source)["newer"])
        # The tested one was taken off the page: the newest is another, and that is said.
        self.assertEqual("097eb754f", one("aaaaaaaaa", listed, source=source)["newer"][0]["release"]["tag"])


class PassedBy(unittest.TestCase):
    def test_a_pre_release_is_none_however_it_is_marked(self):
        early = [release("2.1", 20, prerelease=True), release("2.1", 20, draft=True), release("2.1-alpha1", 20), release("0.9.0.rc4", 20), release("v2.1-beta.2", 20), release("nightly-20300120", 20),
                 release("2.2n", 20, name="Some DS v2.2n Net Dev Build"), release("2.1", 20, name="Some DS 2.1 Release Candidate 1")]
        for answer in early:
            self.assertEqual([], one("2.0", [answer, release("2.0", 1)])["newer"], answer)

    def test_a_finished_release_behind_a_hundred_nightly_ones_is_found(self):
        nightly = [release(f"nightly-{n}", 20, prerelease=True) for n in range(100)]
        self.assertEqual("3.1", one("3.0", nightly, [release("3.1", 9), release("3.0", 1)])["newer"][0]["release"]["tag"])

    def test_a_project_without_releases_goes_by_its_tags(self):
        source = {"github": "some/ds", "from": "tags", "only": "\\d{4}[a-z]?"}
        result = one("2612", [{"name": "nJoy"}, {"name": "2612"}, {"name": "2612a"}, {"name": "2609"}, {"name": "5.0"}], source=source)
        self.assertEqual("2612a", result["newer"][0]["release"]["tag"])
        self.assertEqual("https://github.com/some/ds/tree/2612a", result["newer"][0]["release"]["url"])
        self.assertIn("/tags?", result["asked"][0])

    def test_an_emulator_without_a_public_page_is_looked_up_by_hand(self):
        result = one("1.0", [], source={"none": "sold in a store"})
        self.assertEqual("sold in a store", result["by_hand"][0]["why"])
        self.assertEqual(0, watch.code(result))
        self.assertTrue(all("romm" in address for address in result["asked"]))


class Away(unittest.TestCase):
    def test_a_source_that_is_away_is_said_and_stops_no_other(self):
        listed = {"emulators": [{"id": "a", "plays": [], "builds": [{"name": "Away", "tested": ["1"], "releases": {"github": "a/a"}}]},
                                {"id": "b", "plays": [], "builds": [{"name": "Here", "tested": ["1"], "releases": {"gitlab": "b/b"}}]}]}

        def ask(address):
            if "/a/a/" in address:
                raise watch.NoAnswer("a/a: timed out")
            return [release("5.5.2", 1)] if "romm" in address else [release("2", 9), release("1", 1)]

        result = watch.watch(listed, "5.5.2", ask)
        self.assertEqual((["Away"], ["Here"]), ([o["name"] for o in result["unread"]], [o["name"] for o in result["newer"]]))
        self.assertIn("UNREAD  Away: a/a: timed out", watch.said(result))

    def test_an_answer_that_is_no_list_is_never_taken_for_nothing_new(self):
        for answer in ({"message": "API rate limit exceeded"}, [], ["1.0"], [release("nightly-1", 1, prerelease=True)]):
            result = one("1.0", answer)
            self.assertEqual((1, [], watch.UNREAD), (len(result["unread"]), result["same"][:0], watch.code(result)), answer)
            self.assertNotIn("Some DS", [o["name"] for o in result["same"]])

    def test_it_is_tried_again_unless_the_page_is_not_there(self):
        def gone(code):
            return urllib.error.HTTPError("https://example.test", code, "no", {}, io.BytesIO())
        for error, times in ((OSError("away"), 3), (http.client.IncompleteRead(b"[{"), 3), (http.client.BadStatusLine("x"), 3), (gone(502), 3), (gone(404), 1), (gone(403), 1)):
            with mock.patch.object(watch.urllib.request, "urlopen", side_effect=error) as asked, mock.patch.object(watch.time, "sleep"):
                with self.assertRaises(watch.NoAnswer):
                    watch.fetch("https://api.github.com/x")
                self.assertEqual(times, asked.call_count, error)

    def test_the_token_goes_to_github_alone(self):
        for address, sent in (("https://api.github.com/x", True), ("https://gitlab.com/x", False), ("https://api.github.com.example.test/x", False)):
            with mock.patch.dict(os.environ, {"GITHUB_TOKEN": "t"}), mock.patch.object(watch.urllib.request, "urlopen", return_value=io.BytesIO(b"[]")) as asked:
                watch.fetch(address)
            request = asked.call_args[0][0]
            self.assertEqual(sent, request.has_header("Authorization"), address)
            # Sent on by the one that was asked, as Python itself follows it: the token stays behind.
            onward = urllib.request.HTTPRedirectHandler().redirect_request(request, None, 302, "Found", {}, "https://bad.test/x")
            self.assertEqual("https://bad.test/x", onward.full_url)
            self.assertFalse(onward.has_header("Authorization"), address)

    def test_an_answer_that_is_too_large_or_breaks_off_is_none(self):
        with mock.patch.object(watch, "MOST", 10), mock.patch.object(watch.urllib.request, "urlopen", return_value=io.BytesIO(b"[" + b" " * 20 + b"]")):
            with self.assertRaises(watch.NoAnswer):
                watch.fetch("https://gitlab.com/x")
        # The next source is asked all the same.
        def urlopen(request, timeout):
            if "/a/a/" in request.full_url:
                raise http.client.IncompleteRead(b"[{")
            return io.BytesIO(json.dumps([release("5.5.2" if "romm" in request.full_url else "2", 9)]).encode())
        listed = {"emulators": [{"id": i, "plays": [], "builds": [{"name": i, "tested": ["1"], "releases": {"github": f"{i}/{i}"}}]} for i in "ab"]}
        with mock.patch.object(watch.urllib.request, "urlopen", side_effect=urlopen), mock.patch.object(watch.time, "sleep"):
            result = watch.watch(listed, "5.5.2")
        self.assertEqual((["a"], ["b"]), ([o["name"] for o in result["unread"]], [o["name"] for o in result["newer"]]))


class Issues(unittest.TestCase):
    def test_an_issue_has_the_version_the_notes_and_what_to_test(self):
        issue = one("1.0", [release("1.1", 9, "Fixes a save."), release("1.0", 1)])["newer"][0]["issue"]
        self.assertEqual(("New version: Some DS 1.1", "emulator"), (issue["title"], issue["label"]))
        for part in ("https://github.com/some/ds/releases/tag/1.1", "last tested with 1.0. It may work as it is; it was not tested yet.", "Fixes a save.", "- [ ] A save made in it goes to the server"):
            self.assertIn(part, issue["body"])
        self.assertNotIn(watch.CARD, issue["body"])
        self.assertIn(watch.CARD, one("1.0", [release("1.1", 9)], plays=["ps2"])["newer"][0]["issue"]["body"])

    def test_somebody_elses_text_stays_text(self):
        notes = "@everyone look\n```\n[x](https://bad.test) #12\n````\n- [x] done\x1b[31m\nsaves @you"
        issue = one("1.0", [release("1.1", 9, notes, name="1.1 @all $(id) `id`"), release("1.0", 1)])["newer"][0]["issue"]
        self.assertRegex(issue["title"], r"^New version: Some DS 1\.1$")
        inside = False; fence = None
        for line in issue["body"].split("\n"):
            run = re.match(r"^(`{3,})(text)?$", line)
            if run and (fence is None or run[1] == fence):
                fence = run[1] if fence is None else None
                continue
            if fence is None:
                self.assertNotIn("@", line)
                self.assertNotIn("bad.test", line)
        self.assertIsNone(fence, "a block is left open")
        self.assertNotIn("\x1b", issue["body"])
        odd = one("1.0", [release("1.1`$(x)\n@a", 9), release("1.0", 1)])["newer"][0]["issue"]["title"]
        self.assertRegex(odd, r"^[\w :.+-]+$")

    def test_an_issue_mentions_nobody_and_links_or_closes_nothing(self):
        hostile = "@someone @some/team\nfixes #12, closes some/repo#3 and resolves GH-4\n```\n@someone fixes #12\n~~~\n</details><a href='https://bad.test'>x</a> save"
        listed = [release("1.3-GH-7", 12, hostile, name="@someone fixes #12"), release("1.2@someone#12", 11, hostile + " save @someone"), release("1.1", 9, "saves: fixes #12 @someone"), release("1.0", 1)]
        issue = one("1.0", listed)["newer"][0]["issue"]
        # As GitHub reads it: what stands in a fenced block or between backticks is code, and an address is an address.
        body = re.sub(r"(?ms)^(`{3,})text\n.*?^\1$", "", issue["body"])
        self.assertNotIn("```", body)
        body = re.sub(r"https://github\.com/some/ds/\S+", "", re.sub(r"`[^`\n]*`", "", body))
        for word in ("@", "#", "GH-", "bad.test", "<", "some/repo"):
            self.assertNotIn(word, body)
        self.assertIsNone(re.search(r"(?i)\b(fix(es|ed)?|close[sd]?|resolve[sd]?):?\s+(\S*#|GH-|http)", body))
        for address in re.findall(r"https://\S+", issue["body"].split("**What")[0]):
            self.assertRegex(address, r"^https://github\.com/some/ds/[\w./%-]+$")
        self.assertRegex(issue["title"], r"^New version: Some DS [\w.+-]+$")

    def test_a_release_without_a_name_that_can_be_said_is_passed_by(self):
        source = {"github": "some/ds"}
        self.assertEqual("abc", one("first", [release("!!!", 20), release("---", 21), release("abc", 9), release("first", 1)], source=source)["newer"][0]["release"]["tag"])

    def test_no_line_of_what_is_said_begins_with_strangers_words(self):
        evil = "a\n::warning::b\r\n##[error]c\u2028::error::d"
        result = one("1.0", [release("1.1\n::warning::x", 9, evil + "\nsave " + evil, name=evil), release("1.0", 1)])
        for line in watch.said(result).splitlines():
            self.assertRegex(line, r"^(NEWER   |same    |        |$)")

    def test_romm_has_a_label_and_a_list_of_its_own(self):
        result = watch.watch({"emulators": []}, "5.5.2", lambda address: [release("5.6.0-alpha.1", 20, prerelease=True), release("5.5.3", 9), release("5.5.2", 1)])
        issue = result["newer"][0]["issue"]
        self.assertEqual(("New version: RomM 5.5.3", "romm"), (issue["title"], issue["label"]))
        self.assertIn("python server/try-romm.py 5.5.3", issue["body"])


class Written(unittest.TestCase):
    def test_each_issue_lies_in_a_folder_of_its_own(self):
        import tempfile
        with tempfile.TemporaryDirectory() as folder:
            watch.write(one("1.0", [release("1.1", 9, "Käse"), release("1.0", 1)]), folder)
            place = os.path.join(folder, "issues", "01")
            self.assertEqual(["body.md", "label", "title"], sorted(os.listdir(place)))
            self.assertEqual(["issues", "summary.md", "unread", "watch.json"], sorted(os.listdir(folder)))
            with open(os.path.join(place, "title"), encoding="utf-8") as file:
                self.assertEqual("New version: Some DS 1.1", file.read())
            with open(os.path.join(folder, "watch.json"), encoding="utf-8") as file:
                self.assertEqual("1.1", json.load(file)["newer"][0]["release"]["tag"])


class List(unittest.TestCase):
    def setUp(self):
        with open(watch.LIST, encoding="utf-8") as file:
            self.text = file.read()

    def test_every_source_in_the_list_can_be_asked(self):
        for build in watch.builds(json.loads(self.text), "5.5.2"):
            source = build["source"]
            self.assertEqual(1, len({"github", "gitlab", "none"} & set(source)), build["name"])
            self.assertLessEqual(set(source), {"github", "gitlab", "none", "from", "only"}, build["name"])
            if "only" in source:
                self.assertTrue(re.fullmatch(source["only"], build["tag"]), f"{build['name']}: its own tested version is passed by")

    def test_the_tool_that_adds_emulators_keeps_what_is_watched(self):
        self.assertEqual(self.text, packs.written(json.loads(self.text)))


if __name__ == "__main__":
    unittest.main()
