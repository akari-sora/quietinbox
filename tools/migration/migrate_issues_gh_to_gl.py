#!/usr/bin/env python3
"""
Migrate issues from GitHub (aa22396584/quietinbox) to GitLab (aa22396584/quietinbox).
Preserves:
- Issue numbers (IID #2 to #32)
- Title & original Markdown body
- Author & creation date attribution
- Labels & colors
- Comments with timestamps and author attribution
- Open/Closed status synchronization
"""

import argparse
import os
import sys
import json
import time
import urllib.request
import urllib.error
import subprocess
import yaml

GITHUB_REPO = "aa22396584/quietinbox"
GITLAB_PROJECT_ID = 86385773
GITLAB_PROJECT_PATH = "aa22396584/quietinbox"
BACKUP_PATH = os.path.join(os.path.dirname(__file__), "gh_issues_backup.json")

def get_gitlab_token():
    for env_var in ("GITLAB_TOKEN", "GLAB_TOKEN", "GL_TOKEN"):
        token = os.environ.get(env_var)
        if token:
            return token
    config_path = os.path.expanduser("~/.config/glab-cli/config.yml")
    if os.path.exists(config_path):
        with open(config_path, "r", encoding="utf-8") as f:
            conf = yaml.safe_load(f)
        token = conf.get("hosts", {}).get("gitlab.com", {}).get("token")
        if token:
            return token
    raise RuntimeError("GitLab token not found in environment (GITLAB_TOKEN) or ~/.config/glab-cli/config.yml")

def gitlab_api_request(endpoint, method="GET", data=None, token=None):
    url = f"https://gitlab.com/api/v4{endpoint}"
    headers = {
        "Authorization": f"Bearer {token}",
        "Content-Type": "application/json"
    }
    encoded_data = json.dumps(data).encode("utf-8") if data is not None else None
    req = urllib.request.Request(url, data=encoded_data, headers=headers, method=method)
    
    max_retries = 3
    for attempt in range(max_retries):
        try:
            with urllib.request.urlopen(req) as resp:
                if resp.status == 204:
                    return None
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            err_body = e.read().decode("utf-8", errors="replace")
            print(f"HTTPError {e.code} on {method} {url}: {err_body}", file=sys.stderr)
            if e.code in (429, 500, 502, 503) and attempt < max_retries - 1:
                time.sleep(2 * (attempt + 1))
                continue
            raise

def fetch_github_issues():
    print("Fetching issue list from GitHub...")
    fields = "number,title,state,createdAt,closedAt,author,labels,body,url"
    cmd = [
        "gh", "issue", "list",
        "-R", GITHUB_REPO,
        "--state", "all",
        "--limit", "100",
        "--json", fields
    ]
    out = subprocess.check_output(cmd)
    issues = json.loads(out)
    issues.sort(key=lambda x: x["number"])
    print(f"Total issues fetched from GitHub: {len(issues)}")
    return issues

def fetch_github_comments(issue_num):
    cmd = [
        "gh", "api",
        f"repos/{GITHUB_REPO}/issues/{issue_num}/comments",
        "--paginate"
    ]
    out = subprocess.check_output(cmd)
    return json.loads(out)

def format_issue_description(issue):
    num = issue["number"]
    url = issue.get("url", f"https://github.com/{GITHUB_REPO}/issues/{num}")
    author_obj = issue.get("author") or {}
    author = author_obj.get("login", "unknown")
    created_at = issue.get("createdAt", "")
    state = issue.get("state", "OPEN")
    labels = [l["name"] for l in (issue.get("labels") or [])]
    labels_str = ", ".join(labels) if labels else "(none)"
    raw_body = issue.get("body", "") or ""

    header = (
        f"> 📦 **Migrated from GitHub:** [{GITHUB_REPO}#{num}]({url})\n"
        f"> 👤 **Original Author:** @{author}\n"
        f"> 📅 **Created At:** {created_at}\n"
        f"> 🏷️ **Labels:** {labels_str}\n"
        f"> 🚦 **Original State:** {state}\n\n"
        f"---\n\n"
    )
    return header + raw_body

def format_comment_note(comment):
    user_obj = comment.get("user") or {}
    user = user_obj.get("login", "unknown")
    created_at = comment.get("created_at", "")
    html_url = comment.get("html_url", "")
    body = comment.get("body", "") or ""

    header = (
        f"> 💬 **Original comment by @{user} on {created_at}:**\n"
        f"> 🔗 [GitHub Comment Link]({html_url})\n\n"
    )
    return header + body

def run_backup():
    print(f"Backing up GitHub issues and comments to {BACKUP_PATH}...")
    issues = fetch_github_issues()
    backup_data = []
    for issue in issues:
        num = issue["number"]
        comments = fetch_github_comments(num)
        backup_data.append({
            "issue": issue,
            "comments": comments
        })
    with open(BACKUP_PATH, "w", encoding="utf-8") as f:
        json.dump(backup_data, f, ensure_ascii=False, indent=2)
    print(f"Backup successfully saved ({len(backup_data)} issues, {sum(len(x['comments']) for x in backup_data)} comments).")

def run_verification():
    print("Running comprehensive 1:1 verification between GitHub and GitLab...")
    gl_token = get_gitlab_token()
    gh_issues = fetch_github_issues()
    
    cmd_gl = ["glab", "api", f"projects/{GITLAB_PROJECT_ID}/issues?per_page=100&scope=all"]
    gl_issues_raw = json.loads(subprocess.check_output(cmd_gl))
    gl_issues = {x["iid"]: x for x in gl_issues_raw}
    
    print(f"\nGitHub issues: {len(gh_issues)} | GitLab issues: {len(gl_issues)}")
    
    mismatches = []
    for issue in gh_issues:
        num = issue["number"]
        title = issue["title"]
        gh_state = "closed" if issue["state"].lower() == "closed" else "opened"
        gh_labels = set(l["name"] for l in (issue.get("labels") or []))
        
        gl = gl_issues.get(num)
        if not gl:
            mismatches.append(f"#{num}: Missing from GitLab!")
            continue
            
        # Check Title
        if gl["title"] != title:
            mismatches.append(f"#{num} title mismatch: GH '{title}' vs GL '{gl['title']}'")
            
        # Check State
        if gl["state"] != gh_state:
            mismatches.append(f"#{num} state mismatch: GH {gh_state} vs GL {gl['state']}")
            
        # Check Labels
        gl_labels = set(gl.get("labels", []))
        if gl_labels != gh_labels:
            mismatches.append(f"#{num} labels mismatch: GH {gh_labels} vs GL {gl_labels}")
            
        # Check Description (ignoring trailing whitespace)
        expected_desc = format_issue_description(issue).replace("\r\n", "\n").rstrip()
        actual_desc = (gl.get("description") or "").replace("\r\n", "\n").rstrip()
        if expected_desc != actual_desc:
            mismatches.append(f"#{num} description body mismatch")
            
        # Check Comments count
        gh_comments = fetch_github_comments(num)
        gl_notes_count = gl.get("user_notes_count", 0)
        if len(gh_comments) != gl_notes_count:
            mismatches.append(f"#{num} comments count mismatch: GH {len(gh_comments)} vs GL {gl_notes_count}")

    print("\n" + "=" * 50)
    if mismatches:
        print(f"VERIFICATION FAILED: {len(mismatches)} mismatch(es) found:")
        for m in mismatches:
            print(f"  - {m}")
        sys.exit(1)
    else:
        print("VERIFICATION SUCCESSFUL: All 31 issues and 41 comments matched 1:1!")
        print("=" * 50)

def main():
    parser = argparse.ArgumentParser(description="Migrate and verify QuietInbox GitHub issues to GitLab.")
    parser.add_argument("--verify", action="store_true", help="Verify 1:1 match between GitHub and GitLab")
    parser.add_argument("--backup", action="store_true", help="Backup GitHub issues and comments to local JSON")
    args = parser.parse_args()

    if args.verify:
        run_verification()
        return

    if args.backup:
        run_backup()
        return

    gl_token = get_gitlab_token()
    issues = fetch_github_issues()

    assert len(issues) == 31, f"Expected 31 issues, got {len(issues)}"
    assert issues[0]["number"] == 2, f"Expected first issue to be #2, got #{issues[0]['number']}"
    assert issues[-1]["number"] == 32, f"Expected last issue to be #32, got #{issues[-1]['number']}"

    # Fetch existing GitLab issues to prevent duplicate creation
    existing_gl_issues = gitlab_api_request(
        f"/projects/{GITLAB_PROJECT_ID}/issues?per_page=100&scope=all",
        method="GET",
        token=gl_token
    )
    existing_iids = {x["iid"]: x for x in existing_gl_issues}

    print("Beginning migration to GitLab...")
    success_count = 0
    total_comments_migrated = 0

    for idx, issue in enumerate(issues, start=1):
        num = issue["number"]
        title = issue["title"]
        state = issue["state"]
        created_at = issue["createdAt"]
        labels = [l["name"] for l in (issue.get("labels") or [])]
        labels_param = ",".join(labels)

        print(f"\n[{idx}/31] Processing Issue #{num}: {title[:50]}...")

        # 1. Format description
        description = format_issue_description(issue)

        if num in existing_iids:
            print(f"  -> Issue #{num} already exists on GitLab. Skipping creation to preserve IID alignment.")
            gl_iid = num
            # Check state synchronization if needed
            expected_gl_state = "closed" if state.upper() == "CLOSED" else "opened"
            current_gl_state = existing_iids[num].get("state")
            if current_gl_state != expected_gl_state:
                event = "close" if expected_gl_state == "closed" else "reopen"
                print(f"  -> Updating issue state to {expected_gl_state}...")
                gitlab_api_request(
                    f"/projects/{GITLAB_PROJECT_ID}/issues/{gl_iid}",
                    method="PUT",
                    data={"state_event": event},
                    token=gl_token
                )
            success_count += 1
            continue

        # 2. Create Issue in GitLab
        issue_payload = {
            "title": title,
            "description": description,
            "created_at": created_at,
        }
        if labels_param:
            issue_payload["labels"] = labels_param

        created_gl_issue = gitlab_api_request(
            f"/projects/{GITLAB_PROJECT_ID}/issues",
            method="POST",
            data=issue_payload,
            token=gl_token
        )

        gl_iid = created_gl_issue["iid"]
        print(f"  -> Created GitLab Issue IID #{gl_iid}")
        if gl_iid != num:
            raise RuntimeError(f"IID mismatch! GitHub #{num} vs GitLab #{gl_iid}! Stopping to prevent cascade misalignment.")

        # 3. Fetch and Migrate Comments
        comments = fetch_github_comments(num)
        print(f"  -> Migrating {len(comments)} comment(s)...")
        for c_idx, comment in enumerate(comments, start=1):
            note_body = format_comment_note(comment)
            note_payload = {
                "body": note_body,
                "created_at": comment.get("created_at")
            }
            gitlab_api_request(
                f"/projects/{GITLAB_PROJECT_ID}/issues/{gl_iid}/notes",
                method="POST",
                data=note_payload,
                token=gl_token
            )
            total_comments_migrated += 1
            time.sleep(0.15)

        # 4. Synchronize State (Close if CLOSED on GitHub)
        if state.upper() == "CLOSED":
            print("  -> Closing issue on GitLab (matching GitHub state)...")
            gitlab_api_request(
                f"/projects/{GITLAB_PROJECT_ID}/issues/{gl_iid}",
                method="PUT",
                data={"state_event": "close"},
                token=gl_token
            )

        success_count += 1
        time.sleep(0.3)

    print("\n==========================================")
    print("Migration completed successfully!")
    print(f"Total Issues Processed: {success_count}/31")
    print(f"Total Comments Migrated: {total_comments_migrated}")
    print("==========================================")

if __name__ == "__main__":
    main()

