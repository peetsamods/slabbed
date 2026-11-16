#!/usr/bin/env python3
"""Invoke the owner-managed privacy gate without publishing private patterns."""
import os
from pathlib import Path
import stat
import subprocess
import sys


def configured_file(key):
    result = subprocess.run(['git', 'config', '--global', '--path', '--get', key],
                            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
    if result.returncode:
        raise ValueError('configuration_missing')
    path = Path(result.stdout.strip())
    info = path.lstat()
    if not path.is_absolute() or not stat.S_ISREG(info.st_mode):
        raise ValueError('configuration_file_invalid')
    if info.st_uid != os.getuid() or info.st_mode & 0o077:
        raise ValueError('configuration_permissions_invalid')
    return str(path)


def main():
    try:
        scanner = configured_file('repoSafety.scanner')
        patterns = configured_file('repoSafety.patterns')
        args = sys.argv[1:]
        if not args or args[0] not in ('staged', 'commit-message', 'artifact'):
            raise ValueError('mode_invalid')
        result = subprocess.run([sys.executable, scanner, '--patterns', patterns, *args])
        return result.returncode
    except (OSError, ValueError):
        print('REPO_SAFETY_ERROR configuration_or_invocation_invalid', file=sys.stderr)
        return 4


if __name__ == '__main__':
    raise SystemExit(main())
