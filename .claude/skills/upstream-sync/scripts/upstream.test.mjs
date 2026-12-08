// upstream.mjs 판정 함수 테스트 (실행: node --test .claude/skills/upstream-sync/scripts/upstream.test.mjs)

import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";

import { changedPaths, hashTree, highestReleaseBranch, shouldNotify, treeDigest, untrackedNames } from "./upstream.mjs";

const day = 24 * 60 * 60 * 1000;

test("test_01_가장_높은_버전의_릴리스_브랜치_선택", () => {
  // Given: 자릿수가 다른 버전과 릴리스가 아닌 브랜치가 섞인 목록
  const branches = ["master", "1.9.12/release", "1.10.1/release", "1.10.1/feature/x", "1.10/release", ""];

  // When
  const branch = highestReleaseBranch(branches);

  // Then: 문자열 순서가 아닌 숫자 순서로 비교
  assert.equal(branch, "1.10.1/release");
});

test("test_02_릴리스_브랜치가_없으면_null", () => {
  assert.equal(highestReleaseBranch(["master", "release"]), null);
});

test("test_03_새_변경_묶음은_바로_알림", () => {
  const previous = { fingerprint: "a", at: new Date(1000).toISOString() };

  assert.equal(shouldNotify(previous, "b", 2000), true);
  assert.equal(shouldNotify(undefined, "a", 2000), true);
});

test("test_04_같은_변경_묶음은_7일이_지나야_다시_알림", () => {
  const notifiedAt = Date.parse("2026-12-01T00:00:00Z");
  const previous = { fingerprint: "a", at: new Date(notifiedAt).toISOString() };

  assert.equal(shouldNotify(previous, "a", notifiedAt + 6 * day), false);
  assert.equal(shouldNotify(previous, "a", notifiedAt + 7 * day), true);
});

test("test_05_디렉터리_해시에서_제외_경로와_부산물_제외", () => {
  // Given: 루트의 README.md는 제외 대상, 하위 폴더의 README.md는 대상
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "upstream-test-"));
  fs.mkdirSync(path.join(root, "mod"));
  fs.writeFileSync(path.join(root, "README.md"), "root");
  fs.writeFileSync(path.join(root, "mod", "README.md"), "mod");
  fs.writeFileSync(path.join(root, ".DS_Store"), "x");

  // When
  const hashes = hashTree(root, ["README.md"]);

  // Then
  assert.deepEqual(Object.keys(hashes), ["mod/README.md"]);
  fs.rmSync(root, { recursive: true, force: true });
});

test("test_06_파일_하나인_원본은_파일_이름이_키", () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "upstream-test-"));
  const file = path.join(root, "review-branch.md");
  fs.writeFileSync(file, "a");

  assert.deepEqual(Object.keys(hashTree(file)), ["review-branch.md"]);
  assert.equal(hashTree(path.join(root, "none.md")), null);
  fs.rmSync(root, { recursive: true, force: true });
});

test("test_07_바뀐_경로를_추가_삭제_수정으로_구분", () => {
  const before = { a: "1", b: "2", c: "3" };
  const after = { a: "1", b: "9", d: "4" };

  assert.deepEqual(changedPaths(before, after), [
    { path: "b", change: "수정" },
    { path: "c", change: "삭제" },
    { path: "d", change: "추가" },
  ]);
  assert.equal(treeDigest({ x: "1", y: "2" }), treeDigest({ y: "2", x: "1" }));
});

test("test_08_감시_폴더에서_등록도_제외도_아닌_파일만_새_훅", () => {
  // Given: 등록한 원본 하나, 제외 판정한 파일 하나, 새 파일 둘
  const names = ["skill_context.sh", "guard_device_commands.py", "zeta.py", "compact_focus.py"];

  // When
  const found = untrackedNames(names, ["skill_context.sh"], ["guard_device_commands.py"]);

  // Then: 이름순 정렬
  assert.deepEqual(found, ["compact_focus.py", "zeta.py"]);
  assert.deepEqual(untrackedNames([], ["a"], ["b"]), []);
});
