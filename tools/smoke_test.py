"""Black-box integration checks against an already-running LOCAL Question server.

Creates synthetic local accounts/data and removes them after a successful run.
Never targets a remote production host or prints passwords/cookies/CSRF tokens.
Usage: python tools/smoke_test.py --base-url http://127.0.0.1:18089
"""
import argparse
import http.cookiejar
import json
import secrets
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid


class Client:
    def __init__(self, base):
        self.base = base
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.csrf = None

    def request(self, method, path, data=None, *, form=False, csrf=True, expect=(200,)):
        headers = {'Accept': 'application/json', 'User-Agent': 'Question-Local-Smoke/1.0'}
        if csrf and self.csrf and method not in ('GET', 'HEAD'):
            headers[self.csrf['headerName']] = self.csrf['token']
        body = None
        if data is not None:
            if form:
                body = urllib.parse.urlencode(data).encode()
                headers['Content-Type'] = 'application/x-www-form-urlencoded'
            else:
                body = json.dumps(data, ensure_ascii=False).encode('utf-8')
                headers['Content-Type'] = 'application/json'
        req = urllib.request.Request(self.base + path, data=body, headers=headers, method=method)
        try:
            with self.opener.open(req, timeout=25) as response:
                status, raw = response.status, response.read().decode('utf-8')
        except urllib.error.HTTPError as error:
            status, raw = error.code, error.read().decode('utf-8', errors='replace')
        try:
            value = json.loads(raw) if raw else None
        except json.JSONDecodeError:
            raise AssertionError(f'{method} {path}: expected JSON, got HTTP {status}') from None
        allowed = (expect,) if isinstance(expect, int) else expect
        if status not in allowed:
            code = value.get('code') if isinstance(value, dict) else None
            raise AssertionError(f'{method} {path}: HTTP {status}, expected {allowed}, code={code}')
        return value

    def bootstrap(self):
        result = self.request('GET', '/api/bootstrap')
        self.csrf = result['csrf']
        assert self.csrf['token'] and self.csrf['headerName']
        return result


def check(name):
    print(f'PASS {name}', flush=True)


def forbidden_keys(value):
    if isinstance(value, dict):
        bad = {'password', 'passwordHash', 'ownerKey', 'guestKey', 'csrfToken', 'accessToken'}
        return any(k in bad or forbidden_keys(v) for k, v in value.items())
    if isinstance(value, list):
        return any(forbidden_keys(v) for v in value)
    return False


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--base-url', default='http://127.0.0.1:18089')
    args = parser.parse_args()
    base = args.base_url.rstrip('/')
    if urllib.parse.urlsplit(base).hostname not in {'localhost', '127.0.0.1', '::1'}:
        parser.error('This script only accepts a local development server.')
    a, b = Client(base), Client(base)
    assert a.request('GET', '/health').get('status', '').lower() == 'up'
    assert a.bootstrap()['user'] is None
    b.bootstrap()
    catalog = a.request('GET', '/api/catalog')
    assert len(catalog['jobs']) >= 36
    assert catalog['totals']['questions'] >= 384
    assert any(j['id'] == 'backend' for j in catalog['jobs'])
    check('health, anonymous bootstrap, actual job/question catalog')

    create = {'jobId': 'backend', 'type': 'mixed', 'difficulty': 'all', 'questionCount': 3,
              'readSeconds': 0, 'answerSeconds': 30, 'mode': 'free', 'source': 'all',
              'requestId': str(uuid.uuid4())}
    a.request('POST', '/api/practice-sessions', create, csrf=False, expect=403)
    session = a.request('POST', '/api/practice-sessions', create, expect=(200, 201))
    sid = session['id']
    assert len(session['items']) == 3
    assert len({x['question']['id'] for x in session['items']}) == 3
    same = a.request('POST', '/api/practice-sessions', create, expect=(200, 201))
    assert same['id'] == sid
    changed = dict(create, answerSeconds=60)
    a.request('POST', '/api/practice-sessions', changed, expect=409)
    b.request('GET', f'/api/practice-sessions/{sid}', expect=404)
    check('CSRF, guest ownership, randomized unique questions, creation idempotency')

    first = session['items'][0]
    path = f'/api/practice-sessions/{sid}/answers/{first["id"]}'
    draft = {'answerText': '로컬 통합 검증용 답변입니다. 상황과 선택, 검증 결과를 설명합니다.',
             'selfRating': 'again', 'elapsedSeconds': 12, 'status': 'draft', 'version': first['version']}
    saved = a.request('PUT', path, draft)
    assert saved['version'] > first['version']
    conflict = a.request('PUT', path, dict(draft, answerText='낡은 응답이 덮어쓰면 안 됩니다.'), expect=409)
    assert conflict['code'] == 'VERSION_CONFLICT' and conflict['current']['answerText'] == draft['answerText']
    a.request('POST', f'/api/practice-sessions/{sid}/complete', {}, expect=422)
    saved = a.request('PUT', path, dict(draft, version=saved['version'], status='answered'))
    for item in session['items'][1:]:
        a.request('PUT', f'/api/practice-sessions/{sid}/answers/{item["id"]}',
                  {'answerText': '', 'selfRating': 'unrated', 'elapsedSeconds': 0,
                   'status': 'skipped', 'version': item['version']})
    completed = a.request('POST', f'/api/practice-sessions/{sid}/complete', {})
    assert completed['status'] == 'completed' and completed['answeredCount'] == 1
    assert a.request('POST', f'/api/practice-sessions/{sid}/complete', {})['status'] == 'completed'
    a.request('PUT', path, dict(draft, version=saved['version']), expect=409)
    dashboard = a.request('GET', '/api/dashboard')
    assert dashboard['completedSessions'] >= 1 and dashboard['answeredQuestions'] >= 1
    check('saved drafts, optimistic conflicts, guarded/idempotent completion, actual statistics')

    suffix = uuid.uuid4().hex[:12]
    email_a, email_b = f'qa-{suffix}-a@question.example', f'qa-{suffix}-b@question.example'
    password = 'Local-only-' + secrets.token_urlsafe(20)
    new_password = 'Changed-local-' + secrets.token_urlsafe(20)
    a.request('POST', '/api/auth/register', {'name': '로컬 검증', 'email': email_a, 'password': password}, expect=201)
    assert a.bootstrap()['user'] is not None
    history = a.request('GET', '/api/history?page=0&size=50')
    assert any(x['id'] == sid for x in history['items'])
    b.request('POST', '/api/auth/register', {'name': '다른 검증 계정', 'email': email_b, 'password': password}, expect=201)
    b.bootstrap()
    b.request('GET', f'/api/practice-sessions/{sid}', expect=404)
    check('registration, session rotation/CSRF refresh, guest-to-account adoption, account ownership')

    question_body = {'jobId': 'backend', 'type': 'technical', 'difficulty': 'intermediate',
                     'prompt': '로컬 검증에서만 사용하는 비공개 질문을 설명해주세요.',
                     'intent': '사용자 질문의 소유권과 영속성을 검증합니다.',
                     'answerGuide': ['상황을 설명한다.', '결정을 설명한다.', '결과를 확인한다.'],
                     'followUps': ['다른 선택도 검토했나요?'], 'tags': ['로컬검증']}
    custom = a.request('POST', '/api/questions', question_body, expect=201)
    qid = custom['id']
    assert custom['owned'] and custom['source'] == 'personal'
    b.request('GET', f'/api/questions/{qid}', expect=404)
    assert any(q['id'] == qid for q in a.request('GET', '/api/questions?mine=true&size=50')['items'])
    selected_body = dict(create, requestId=str(uuid.uuid4()), source='selected',
                         type='technical', questionCount=1, questionIds=[qid])
    selected = a.request('POST', '/api/practice-sessions', selected_body, expect=201)
    assert selected['questionCount'] == 1 and selected['items'][0]['question']['id'] == qid
    answer = selected['items'][0]
    assert answer['questionAvailable'] and not answer['answerText']
    a.request('PUT', f'/api/practice-sessions/{selected["id"]}/answers/{answer["id"]}',
              {'answerText': '복습 연결을 확인하는 로컬 합성 답변입니다.', 'selfRating': 'again',
               'elapsedSeconds': 5, 'status': 'answered', 'version': answer['version']})
    a.request('POST', f'/api/practice-sessions/{selected["id"]}/complete', {})
    queue = a.request('GET', '/api/review-queue?job=backend&type=technical&size=50')
    queued = next(item for item in queue['items'] if item['question']['id'] == qid)
    assert queued['lastAnswerText'] == '복습 연결을 확인하는 로컬 합성 답변입니다.'
    assert queued['previousSessionId'] == selected['id']
    assert not any(item['question']['id'] == qid for item in b.request('GET', '/api/review-queue')['items'])
    assert a.request('POST', '/api/practice-sessions', selected_body, expect=201)['id'] == selected['id']
    retry_body = dict(selected_body, requestId=str(uuid.uuid4()))
    retry = a.request('POST', '/api/practice-sessions', retry_body, expect=201)
    answer = retry['items'][0]
    assert not answer['answerText'] and answer['selfRating'] == 'unrated'
    a.request('PUT', f'/api/practice-sessions/{retry["id"]}/answers/{answer["id"]}',
              {'answerText': '다시 정리한 별도의 답변입니다.', 'selfRating': 'confident',
               'elapsedSeconds': 8, 'status': 'answered', 'version': answer['version']})
    a.request('POST', f'/api/practice-sessions/{retry["id"]}/complete', {})
    assert not any(item['question']['id'] == qid for item in a.request('GET', '/api/review-queue?size=50')['items'])
    assert a.request('GET', f'/api/practice-sessions/{selected["id"]}')['items'][0]['selfRating'] == 'again'
    check('selected single question, private review ownership, previous answer, fresh retry and latest rating removal')
    private_session = a.request('POST', '/api/practice-sessions',
                                dict(create, requestId=str(uuid.uuid4()), source='mine'), expect=(200, 201))
    assert private_session['questionCount'] == 1
    changed_question = dict(question_body, version=custom['version'], prompt='수정된 비공개 질문의 내용과 검증 방법을 설명해주세요.')
    updated = a.request('PUT', f'/api/questions/{qid}', changed_question)
    a.request('PUT', f'/api/questions/{qid}', changed_question, expect=409)
    a.request('DELETE', f'/api/questions/{qid}?version={updated["version"]}')
    snapshot = a.request('GET', f'/api/practice-sessions/{private_session["id"]}')
    assert snapshot['items'][0]['question']['prompt'] == question_body['prompt']
    assert not snapshot['items'][0]['questionAvailable']
    assert a.request('POST', '/api/practice-sessions', selected_body, expect=201)['id'] == selected['id']
    check('private question CRUD/ownership/version checks and durable session snapshots')

    public_id = first['question']['id']
    assert a.request('POST', f'/api/bookmarks/{public_id}', {})['bookmarked']
    assert a.request('POST', f'/api/bookmarks/{public_id}', {})['bookmarked']
    assert a.request('GET', '/api/questions?bookmarked=true')['totalElements'] == 1
    assert a.request('DELETE', f'/api/bookmarks/{public_id}')['bookmarked'] is False
    assert a.request('DELETE', f'/api/bookmarks/{public_id}')['bookmarked'] is False
    exported = a.request('GET', '/api/account/export')
    assert not forbidden_keys(exported)
    check('bookmark idempotency, filtered queries, private export without credentials')

    user = a.request('PUT', '/api/account', {'name': '이름 변경 검증', 'preferredJob': 'frontend'})
    assert user['name'] == '이름 변경 검증' and user['preferredJob'] == 'frontend'
    a.request('POST', '/api/account/password', {'currentPassword': password, 'newPassword': new_password})
    a.request('POST', '/api/auth/logout', {})
    assert a.bootstrap()['user'] is None
    a.request('POST', '/api/auth/login', {'username': email_a, 'password': password}, form=True, expect=401)
    a.request('POST', '/api/auth/login', {'username': email_a, 'password': new_password}, form=True)
    assert a.bootstrap()['user'] is not None
    b.request('DELETE', f'/api/history/{sid}', expect=404)
    a.request('DELETE', f'/api/history/{sid}')
    a.request('GET', f'/api/practice-sessions/{sid}', expect=404)
    a.request('DELETE', '/api/account', {'password': new_password})
    assert a.bootstrap()['user'] is None
    assert b.bootstrap()['user'] is not None
    b.request('DELETE', '/api/account', {'password': password})
    assert b.bootstrap()['user'] is None
    check('profile/password/logout/login, history deletion, isolated account deletion and cleanup')
    print('PASS all local black-box checks', flush=True)


if __name__ == '__main__':
    try:
        main()
    except (AssertionError, urllib.error.URLError, KeyError) as error:
        print(f'FAIL {error}', file=sys.stderr)
        sys.exit(1)
