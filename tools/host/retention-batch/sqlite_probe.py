#!/usr/bin/env python3
"""Supplementary SQLite interleavings, NOT an Android/Room/SQLCipher execution.
Query strings are from MessageDao.expiredIds/delete and MediaDao.forMessages/delete
at GitLab project 86385773 / 974401435e32ca0d856fdca7324a8a29c1bd7434.
"""
import sqlite3
import tempfile
from pathlib import Path

SELECT = 'SELECT id FROM message WHERE expiresAtEpochMs IS NOT NULL AND expiresAtEpochMs < :now LIMIT :limit'


def scenario(atomic: bool, mutation: str) -> tuple:
    with tempfile.TemporaryDirectory() as tmp:
        name = str(Path(tmp) / 'synthetic.db')
        first = sqlite3.connect(name, isolation_level=None)
        writer = sqlite3.connect(name, isolation_level=None)
        try:
            first.executescript('''
                PRAGMA journal_mode=WAL;
                CREATE TABLE message(id INTEGER PRIMARY KEY, expiresAtEpochMs INTEGER);
                CREATE TABLE media_blob(id INTEGER PRIMARY KEY, messageId INTEGER);
                INSERT INTO message VALUES (1, 10);
                INSERT INTO media_blob VALUES (1, 1);
            ''')
            def selected():
                return [r[0] for r in first.execute(SELECT, {'now': 20, 'limit': 500})]
            ids = [] if atomic else selected()
            # A real, separate connection commits before the retention transaction acquires ownership.
            if mutation == 'extended':
                writer.execute('UPDATE message SET expiresAtEpochMs=30 WHERE id=1')
            elif mutation == 'indefinite':
                writer.execute('UPDATE message SET expiresAtEpochMs=NULL WHERE id=1')
            elif mutation == 'deleted':
                writer.execute('DELETE FROM message WHERE id=1')
            first.execute('BEGIN IMMEDIATE')
            if atomic:
                ids = selected()
            if ids:
                placeholders = ','.join('?' for _ in ids)
                first.execute(f'DELETE FROM media_blob WHERE messageId IN ({placeholders})', ids)
                first.execute(f'DELETE FROM message WHERE id IN ({placeholders})', ids)
            first.execute('COMMIT')
            return len(ids), first.execute('SELECT id,expiresAtEpochMs FROM message').fetchall(), first.execute('SELECT id FROM media_blob').fetchall()
        finally:
            writer.close(); first.close()


def main():
    expected = {
        'extended': (0, [(1, 30)], [(1,)]),
        'indefinite': (0, [(1, None)], [(1,)]),
        'deleted': (0, [], [(1,)]),  # Orphan cleanup is outside this expired-batch-only model.
        'none': (1, [], []),
    }
    for mutation, goal in expected.items():
        before, after = scenario(False, mutation), scenario(True, mutation)
        print(f'{mutation}: old={before!r}, new={after!r}, expected={goal!r}')
        assert after == goal
        if mutation != 'none':
            assert before != goal
        else:
            assert before == goal
    print('SQLITE: 4 schedules match fixed contract; old order fails 3 counterexamples')


if __name__ == '__main__':
    main()
