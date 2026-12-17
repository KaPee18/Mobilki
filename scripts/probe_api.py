#!/usr/bin/env python3
"""Bounded football-data.org v4 probe. Token is never printed or persisted.

Successful sports responses are stored in ignored .local/football-data-probe.
TLS verification stays enabled; calls are sequential and spaced for the free plan.
"""
import argparse
import datetime
import json
import os
from pathlib import Path
import ssl
import time
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[1]


def load_token():
    props = {}
    path = ROOT / 'local.properties'
    if path.exists():
        for line in path.read_text().splitlines():
            if '=' in line and not line.lstrip().startswith('#'):
                key, value = line.split('=', 1)
                props[key.strip()] = value.strip()
    return (os.getenv('FOOTBALL_DATA_TOKEN') or props.get('FOOTBALL_DATA_TOKEN') or '').strip().strip('\"\'')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--team', type=int, default=86)
    parser.add_argument('--season', type=int, help='Omit to use current seasons')
    parser.add_argument('--max-requests', type=int, default=6)
    parser.add_argument('--delay', type=float, default=7.0)
    args = parser.parse_args()
    if args.team <= 0 or args.max_requests <= 0 or args.delay < 0:
        parser.error('Invalid team, budget or delay')
    token = load_token()
    if not token:
        print('Brak FOOTBALL_DATA_TOKEN w local.properties lub środowisku.')
        return 2
    folder = ROOT / '.local' / 'football-data-probe' / datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    folder.mkdir(parents=True, exist_ok=True)
    records = []
    stopped = False

    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            return None

    opener = urllib.request.build_opener(NoRedirect())

    def request(endpoint):
        nonlocal stopped
        if stopped or len(records) >= args.max_requests:
            return None
        if records:
            time.sleep(args.delay)
        record = {'endpoint': endpoint}
        records.append(record)
        start = time.monotonic()
        req = urllib.request.Request('https://api.football-data.org/v4/' + endpoint, headers={'X-Auth-Token': token})
        try:
            with opener.open(req, timeout=30) as response:
                body = json.load(response)
                record.update(http=response.status, remaining=response.headers.get('X-RequestsAvailable'))
                if body.get('errorCode'):
                    record['error_code'] = body['errorCode']
                    stopped = True
                    return None
                filename = f'{len(records):02d}.json'
                (folder / filename).write_text(json.dumps(body, ensure_ascii=False, indent=2) + '\n')
                record['file'] = filename
                if 'matches' in body:
                    record['match_count'] = len(body['matches'])
                    record['season_starts'] = sorted({m['season']['startDate'] for m in body['matches']})
                    record['selected_team_matches'] = sum(m['homeTeam'].get('id') == args.team or m['awayTeam'].get('id') == args.team for m in body['matches'])
                if 'standings' in body:
                    record['standing_rows'] = sum(len(g['table']) for g in body['standings'] if g['type'] == 'TOTAL')
                return body
        except urllib.error.HTTPError as error:
            record.update(http=error.code, failure='http', retry_after=error.headers.get('Retry-After'))
            stopped = True
        except urllib.error.URLError as error:
            record['failure'] = 'tls_verification' if isinstance(error.reason, ssl.SSLCertVerificationError) else 'network'
            stopped = True
        except (ValueError, TimeoutError):
            record['failure'] = 'timeout_or_invalid_json'
            stopped = True
        finally:
            record['elapsed_ms'] = round((time.monotonic() - start) * 1000)
            print(json.dumps(record, ensure_ascii=False), flush=True)
        return None

    team = request(f'teams/{args.team}')
    catalog = request('competitions') if team else None
    if team and catalog:
        participating = {c['id'] for c in team.get('runningCompetitions', [])}
        for competition in catalog.get('competitions', []):
            if competition['id'] not in participating:
                continue
            suffix = f'?season={args.season}' if args.season is not None else ''
            request(f"competitions/{competition['id']}/matches{suffix}")
            if competition['type'] in ('LEAGUE', 'LEAGUE_CUP') or competition.get('code') == 'CL':
                request(f"competitions/{competition['id']}/standings{suffix}")
    report = {'provider': 'football-data.org', 'team': args.team, 'season': args.season or 'current',
              'requests': records, 'official_schedule_comparison': 'pending'}
    (folder / 'report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n')
    print('Raport:', folder / 'report.json')
    return 1 if stopped else 0


if __name__ == '__main__':
    raise SystemExit(main())
