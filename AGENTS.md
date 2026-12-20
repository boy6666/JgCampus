# AGENTS.md — 协作规则（所有会话必读）

> 2026-12-20 用户制定。任何会话在本仓库做**功能开发或 bug 修复**一律遵守本规则。
> 会话开工顺序：先读 `progress.txt` 与 `lessons.md`（本地记忆件），再按下面纪律选分支。

## 分支与工作区纪律（做功能 / 修复 bug 时）

1. **开工前先查有没有对应分支**：
   - `git fetch && git branch -a`（另看 `git worktree list`）；
   - **有对应分支** → 拉到最新（`git pull` / fetch 后 reset 到 origin 同名分支），在该分支**对应的 worktree** 里工作；没有 worktree 就为它新建一个（`git worktree add <目录> <分支>`），绝不占用主工作区；
   - **没有对应分支** → 从最新 main 新建（命名：`feat/<功能名>` / `fix/<问题名>`），并立即为它新建独立 worktree 后再动工。
2. **一直在该分支 + 该工作区工作到完毕**：实现 + 测试全绿 + `assembleDebug` 通过才算完；中途不在主工作区切分支、不把半成品混进别的分支。
3. **收尾三连，缺一不可**：提交（按 TDD 任务粒度，见 IMPLEMENTATION_PLAN）→ `git push -u origin <分支>` **成功** → 创建 PR（`gh pr create`，目标 main）**成功**。
4. **PR 成功后才删除本地工作区**：`git worktree remove <目录>` + 删本地分支；PR 未走完（push 失败/PR 未建）前，工作区保留不删。
5. **永不提交/推送**：`spec/`、`tmp/`、`progress.txt`、`lessons.md`（.gitignore 已挡，push 前仍按 SDD 防呆流程核对文件清单）。
6. 纯文档/规格修订（本文件、`嘉庚校园App/` 下的文档）可直接在主工作区 main 上提交；功能与 bug 修复必须走上面 1-4 的分支流程。

## 会话分工现状（动态，以 progress.txt 为准）

- 本项目允许多会话并行：每个会话一个分支 + 一个 worktree（例：`JgCampus` = main/规划与规格，`JgCampus-p5` = feat/electric-fee）；
- 并行纪律与当前分工每次会话结束前写回 `progress.txt`。
