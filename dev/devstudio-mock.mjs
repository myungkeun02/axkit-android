// Dev Studio v2 for the fake ax-hq Mac (ios/dev/ax-hq-mock.mjs): every read/action/stream/attach/preview/devprs field of
// docs/features/devstudio-v2.md with Korean sample data. Two hosts (server + devmac, both online), ~40 sessions across
// claude-code / codex / antigravity / studio, a parent with two forked children, a multi-participant session and one
// session on devmac that keeps running: deltas + tool events every ~400 ms on dev/stream.
// No dependencies.
import { randomBytes } from 'node:crypto';

const TICK_MS = 400;
const iso = (d) => d.toISOString();
const ago = (min) => new Date(Date.now() - min * 60_000);
const uuid = (n) => `${String(n).padStart(8, '0')}-4a1b-4c2d-8e3f-${String(n * 7919).padStart(12, '0').slice(-12)}`;

// ---------- static data ----------
export const hosts = [
  { id: 'server', label: '서버 맥', online: true },
  { id: 'devmac', label: '개발 맥', online: true },
];

export const models = [
  { id: 'claude:opus', label: 'Claude Opus 5.5', vendor: 'claude', model: 'claude-opus-5-5', summary: '깊은 설계 · 복잡한 구현 · 정밀 검토' },
  { id: 'claude:sonnet', label: 'Claude Sonnet 5.5', vendor: 'claude', model: 'claude-sonnet-5-5', summary: '빠른 구현 · 리팩터링 · 일반 작업' },
  { id: 'codex:gpt-6-astra', label: 'Codex gpt-6-astra', vendor: 'codex', model: 'gpt-6-astra', summary: 'OpenAI Codex · 구현 · 교차 검토' },
  { id: 'agy:gemini-4-neon-high', label: 'Gemini 4 Neon High (agy)', vendor: 'agy', model: 'gemini-4-neon-high', summary: '교차 검토 · 넓은 맥락 분석 · 구현' },
  { id: 'agy:gemini-4-neon-medium', label: 'Gemini 4 Neon Med (agy)', vendor: 'agy', model: 'gemini-4-neon-medium', summary: '빠른 분석 · 수정 · 교차 검토' },
  { id: 'agy:claude-opus-5-5-high', label: 'Claude Opus High (agy)', vendor: 'agy', model: 'claude-opus-5-5-high', summary: 'agy 경유 Claude Opus 고성능 실행' },
];
const modelById = (id) => models.find((m) => m.id === id) ?? models[0];
const vendorOf = (id) => modelById(id).vendor;

const repoList = [
  { name: 'ax-hq', host: 'server', path: '/Users/me/dev/ax-hq', branch: 'main', dirtyCount: 0, remote: 'https://github.com/acme/ax-hq.git' },
  { name: 'notes-app', host: 'server', path: '/Users/me/dev/notes-app', branch: 'main', dirtyCount: 2, remote: 'https://github.com/acme/notes-app.git' },
  { name: 'ax-hq', host: 'devmac', path: '/Users/me/dev/ax-hq', branch: 'me/devstudio-v2', dirtyCount: 5, remote: 'https://github.com/acme/ax-hq.git' },
  { name: 'ax-v2', host: 'devmac', path: '/Users/me/dev/ax-v2', branch: 'main', dirtyCount: 12 },
  { name: 'shop-app', host: 'devmac', path: '/Users/me/dev/shop-app', branch: 'fix/payment-retry', dirtyCount: 3, remote: 'https://github.com/acme/shop-app.git' },
  { name: 'ax-kit', host: 'devmac', path: '/Users/me/dev/ax-kit', branch: 'main', dirtyCount: 0, remote: 'https://github.com/acme/ax-kit.git' },
];
export const repos = repoList.map((r) => ({ id: r.name, ...r }));

const TITLES = [
  '결제 재시도 로직 고치기', '로그인 화면 다크 모드', '푸시 알림 묶음 처리', 'SSE 재연결 버그', '캘린더 월 보기 성능',
  '문서 검색 한글 형태소', '결재 카드 만료 표시', '사용량 차트 축 겹침', 'Discord 봇 끄기 옵션', '하드웨어 뷰 온도 센서',
  '세션 목록 페이지네이션', 'PR 체크 상태 표시', '시뮬레이터 미리보기', '웹 미리보기 프록시', '첨부 이미지 크기 제한',
  '토큰 회전 테스트', '오프라인 노드 표시', '팀장 아바타 캐시', '스레드 접기 애니메이션', '메일 초안 카드',
  'APNs 우선순위 조정', '423 잠금 해제 흐름', '키체인 저장 실패 처리', 'CSV 내보내기', '위치 샘플 정리',
  'Codex 세션 파서', '모델 등급 설명 문구', '대화 검색 하이라이트', 'iPad 사이드바 레이아웃', '앱 버전 표시',
];
const LINES = [
  '변경 사항을 정리했어요. 테스트 12개 모두 통과했어요.', '원인은 재시도 간격이 0으로 들어간 거였어요.', '타입 오류 3곳 고쳤어요. pnpm typecheck 통과.',
  'PR 올릴 준비가 됐어요. 리뷰 부탁드려요.', '로그를 보니 토큰이 만료된 뒤 재요청이 없었어요.', '스크린샷 기준으로 여백을 8pt 줄였어요.',
];
const FILES = ['src/app/views/dev-studio.ts', 'src/dev-studio/runner.ts', 'Sources/AXCore/APIClient.swift', 'src/payments/retry.ts', 'tests/payments.test.ts', 'Apps/iOS/DevTab/SessionList.swift'];

// ---------- sessions ----------
/** @type {Map<string, any>} */
const sessions = new Map();
let turnSeq = 0;
const tid = (p) => `${p}-${(++turnSeq).toString(36)}`;

function tool(kind, i) {
  const f = FILES[i % FILES.length];
  if (kind === 0) return { id: tid('tool'), name: 'Read', summary: f, input: JSON.stringify({ file_path: f }), output: `// ${f}\nexport function main() {\n  return 42;\n}`, status: 'done' };
  if (kind === 1) return { id: tid('tool'), name: 'Edit', summary: f, input: JSON.stringify({ file_path: f, old_string: 'retry = 0', new_string: 'retry = backoff(n)' }), output: '파일을 고쳤어요', status: 'done' };
  return { id: tid('tool'), name: 'Bash', summary: 'pnpm vitest run tests/payments.test.ts', input: 'pnpm vitest run tests/payments.test.ts', output: ' ✓ tests/payments.test.ts (12 tests) 340ms\n Test Files  1 passed (1)', status: 'done' };
}

function genTurns(n, model, startMin, i) {
  const turns = [];
  for (let k = 0; k < n; k++) {
    const at = iso(ago(startMin - k * 3));
    if (k % 2 === 0) turns.push({ id: tid('u'), role: 'user', text: k === 0 ? `${TITLES[i % TITLES.length]} 해 줘. 관련 테스트도 같이 봐 줘.` : '좋아요, 그다음 단계도 진행해 줘.', at, status: 'done' });
    else turns.push({
      id: tid('a'), role: 'assistant', model, vendor: vendorOf(model), text: LINES[(i + k) % LINES.length], at, status: 'done',
      tools: [tool(0, i + k), tool(1, i + k), tool(2, i + k)].slice(0, 1 + ((i + k) % 3)),
      ...(k === n - 1 ? { diffStat: ' 2 files changed, 18 insertions(+), 4 deletions(-)' } : {}),
      usage: { inputTokens: 12000 + k * 500, outputTokens: 800 + k * 40, costUsd: 0.04 + k * 0.01, durationMs: 18000 + k * 2000 },
    });
  }
  return turns;
}

function addSession(s) {
  const turns = s.turns ?? [];
  const last = [...turns].reverse().find((t) => t.text);
  sessions.set(s.id, {
    participants: [s.model], status: 'idle', deletable: s.source === 'studio', unreadMessages: 0,
    createdAt: turns[0]?.at ?? iso(ago(600)), updatedAt: turns.at(-1)?.at ?? iso(ago(600)),
    lastLine: (last?.text ?? '').replace(/\s+/g, ' ').slice(0, 100),
    ...s, turns,
  });
}

function repoFor(i) { return repoList[i % repoList.length]; }

(function seed() {
  const sources = [
    ...Array(14).fill('claude-code'), ...Array(8).fill('codex'), ...Array(8).fill('antigravity'), ...Array(5).fill('studio'),
  ];
  sources.forEach((source, i) => {
    const r = repoFor(i);
    const model = source === 'codex' ? 'codex:gpt-6-astra' : source === 'antigravity' ? 'agy:gemini-4-neon-high' : i % 3 === 0 ? 'claude:sonnet' : 'claude:opus';
    const prefix = source === 'claude-code' ? 'claude' : source === 'codex' ? 'codex' : source === 'antigravity' ? 'agy' : 'studio';
    const local = `${prefix}:${source === 'studio' ? randomBytes(6).toString('hex') : uuid(i + 1)}`;
    const id = r.host === 'server' ? local : `${r.host}/${local}`;
    const n = 2 + ((i * 5) % 11);
    addSession({
      id, host: r.host, source, title: TITLES[i % TITLES.length], repoName: r.name, repoPath: r.path, ...(r.remote ? { repoRemote: r.remote } : {}),
      branch: i % 4 === 0 ? `fix/${['payment-retry', 'sse-reconnect', 'dark-mode', 'pagination'][i % 4 === 0 ? (i / 4) % 4 : 0]}` : r.branch,
      model, turns: genTurns(n, model, 30 + i * 47, i), turnCount: n,
      ...(i === 0 ? { pr: { number: 158, state: 'OPEN', checks: 'pending', url: 'https://github.com/acme/ax-hq/pull/158' } } : {}),
      ...(i === 4 ? { pr: { number: 151, state: 'MERGED', checks: 'success', url: 'https://github.com/acme/ax-hq/pull/151' } } : {}),
      ...(i === 8 ? { pr: { number: 42, state: 'OPEN', checks: 'failure', url: 'https://github.com/acme/shop-app/pull/42' } } : {}),
    });
  });

  // parent + two forked children (worktrees) on devmac
  const parentId = 'devmac/studio:parent0001';
  const parentTurns = genTurns(6, 'claude:opus', 95, 3);
  addSession({ id: parentId, host: 'devmac', source: 'studio', title: '결제 모듈 리팩터링 (상위)', repoName: 'shop-app', repoPath: '/Users/me/dev/shop-app', branch: 'main', model: 'claude:opus', turns: parentTurns, turnCount: 6 });
  const kids = [
    { id: 'devmac/studio:child0001', title: '결제 재시도 백오프', branch: 'ax/payment-backoff-3f2a', slug: 'payment-backoff-3f2a', model: 'codex:gpt-6-astra', min: 70 },
    { id: 'devmac/studio:child0002', title: '환불 웹훅 서명 검증', branch: 'ax/refund-webhook-9c1d', slug: 'refund-webhook-9c1d', model: 'claude:sonnet', min: 55 },
  ];
  for (const k of kids) {
    const turns = genTurns(4, k.model, k.min, 7);
    addSession({ id: k.id, host: 'devmac', source: 'studio', title: k.title, repoName: 'shop-app', repoPath: `/Users/me/dev/shop-app/.ax-worktrees/${k.slug}`, branch: k.branch, model: k.model, parentId, worktree: true, turns, turnCount: 4 });
    parentTurns.push({ id: tid('m'), role: 'message', text: `하위 세션 "${k.title}" 작업이 끝났어요 (브랜치 ${k.branch}): ${LINES[1]}`, at: iso(ago(k.min - 10)), status: 'done', from: { sessionId: k.id, title: k.title, host: 'devmac' } });
  }
  sessions.get(parentId).unreadMessages = 2;
  sessions.get(parentId).turnCount = parentTurns.length;
  sessions.get(parentId).updatedAt = parentTurns.at(-1).at;

  // multi-participant session (claude builds, codex reviews, agy checks)
  const mt = [
    { id: tid('u'), role: 'user', text: '@claude 세션 목록 API에 페이지네이션 넣고 @codex 리뷰, @agy 성능 봐 줘', at: iso(ago(25)), status: 'done' },
    { id: tid('a'), role: 'assistant', model: 'claude:opus', vendor: 'claude', text: 'cursor 기반 페이지네이션을 넣었어요. limit 기본 50, 최대 200이에요.', at: iso(ago(23)), status: 'done', tools: [tool(0, 0), tool(1, 0), tool(2, 0)], diffStat: ' 3 files changed, 64 insertions(+), 12 deletions(-)' },
    { id: tid('a'), role: 'assistant', model: 'codex:gpt-6-astra', vendor: 'codex', text: 'cursor가 숫자가 아닐 때 0으로 떨어지는 건 좋아요. total 계산이 필터 뒤에 되는지 확인했어요 — 맞아요.', at: iso(ago(21)), status: 'done', tools: [{ id: tid('tool'), name: 'Bash', summary: 'rg -n "nextCursor" src', input: 'rg -n "nextCursor" src', output: 'src/dev-studio/hub.ts:212: nextCursor', status: 'done' }] },
    { id: tid('a'), role: 'assistant', model: 'agy:gemini-4-neon-high', vendor: 'agy', text: '세션 2,000개 기준 목록 응답 38ms, 첫 스캔 1.7초예요. 캐시가 잘 먹어요.', at: iso(ago(19)), status: 'done' },
    { id: tid('r'), role: 'review', model: 'codex:gpt-6-astra', vendor: 'codex', text: '전반적으로 좋아요. 한 가지만 고쳐 주세요.', at: iso(ago(18)), status: 'done', review: { verdict: 'changes_requested', summary: '전반적으로 좋아요. 한 가지만 고쳐 주세요.', issues: [{ severity: 'medium', file: 'src/dev-studio/hub.ts', detail: 'q 검색이 대소문자를 구분해요. toLocaleLowerCase로 맞춰 주세요.' }, { severity: 'low', detail: 'limit 상한 테스트가 없어요.' }] } },
    { id: tid('u'), role: 'user', text: '반영해 줘', at: iso(ago(16)), status: 'done', images: [{ id: 'att-sample-0000001', url: 'dev/attach/att-sample-0000001', name: '목록 화면.png' }] },
    { id: tid('a'), role: 'assistant', model: 'claude:opus', vendor: 'claude', text: '검색을 소문자로 맞추고 limit 상한 테스트를 추가했어요.', at: iso(ago(14)), status: 'done', tools: [tool(1, 2), tool(2, 2)] },
  ];
  addSession({ id: 'studio:multi0001', host: 'server', source: 'studio', title: '세션 목록 페이지네이션 (멀티 에이전트)', repoName: 'ax-hq', repoPath: '/Users/me/dev/ax-hq', branch: 'me/session-paging', model: 'claude:opus', participants: ['claude:opus', 'codex:gpt-6-astra', 'agy:gemini-4-neon-high'], turns: mt, turnCount: mt.length, pr: { number: 160, state: 'OPEN', checks: 'success', url: 'https://github.com/acme/ax-hq/pull/160' } });

  // the session that never stops running (devmac)
  addSession({ id: 'devmac/studio:live00001', host: 'devmac', source: 'studio', title: '개발 탭 스트리밍 화면 만들기', repoName: 'ax-v2', repoPath: '/Users/me/dev/ax-v2', branch: 'feat/dev-tab', model: 'claude:opus', participants: ['claude:opus', 'codex:gpt-6-astra'], turns: genTurns(4, 'claude:opus', 12, 5), turnCount: 4 });
})();

// ---------- sub-agents (real server: Claude Agent/Task, Codex sub-agent threads, Antigravity invoke_subagent) ----------
const subagentsOf = new Map();
(function seedSubagents() {
  const add = (parentId, subs) => {
    const s = sessions.get(parentId);
    if (!s) return;
    const asst = [...s.turns].reverse().find((t) => t.role === 'assistant');
    subagentsOf.set(parentId, subs.map((x, i) => {
      const turns = [
        { id: tid('u'), role: x.vendor === 'agy' ? 'system' : 'user', text: x.task, at: iso(ago(30 - i)), status: 'done' },
        { id: tid('a'), role: 'assistant', model: x.model, vendor: x.vendor, text: x.answer, at: iso(ago(28 - i)), status: 'done', tools: [tool(0, i), tool(2, i)] },
      ];
      if (asst) (asst.tools ??= []).push({ id: tid('tool'), name: 'Agent', summary: x.title, input: JSON.stringify({ description: x.title }), output: x.answer, status: 'done', subagentId: x.id });
      return { id: x.id, title: x.title, model: x.model, status: 'idle', turnCount: turns.length, lastLine: x.answer.slice(0, 100), updatedAt: turns.at(-1).at, turns };
    }));
  };
  add('studio:multi0001', [
    { id: 'a1b2c3d4e5f60001', title: '세션 목록 코드 조사', model: 'claude:sonnet', vendor: 'claude', task: 'src/dev-studio에서 목록 페이지네이션이 어디서 되는지 찾아줘', answer: 'hub.ts의 list()에서 cursor를 숫자로 받아 잘라요.' },
    { id: 'a1b2c3d4e5f60002', title: '테스트 돌리기', model: 'claude:sonnet', vendor: 'claude', task: 'pnpm vitest run tests/dev-studio-*.test.ts', answer: '52개 모두 통과했어요.' },
  ]);
  const agy = [...sessions.values()].find((s) => s.source === 'antigravity');
  if (agy) add(agy.id, [{ id: 'f7a4a322-24e9-481c-b0bc-b78cabb25515', title: '보안 감사 (research)', model: 'agy:gemini-4-neon-medium', vendor: 'agy', task: '결제 모듈의 보안을 감사하세요.', answer: '멱등성 키가 없어 중복 결제가 가능해요.' }]);
})();

// ---------- streams ----------
const subs = new Map(); // sessionId -> Set<write>
const rings = new Map(); // sessionId -> [{seq, type, data}]
const seqs = new Map();
const summarySubs = new Set();

function summaryOf(s) {
  const { turns: _t, live: _l, queue: _q, stopRequested: _s, _collab: _c, ...rest } = s;
  return { ...rest, turnCount: s.turns.length };
}

function emit(sessionId, type, data) {
  const seq = (seqs.get(sessionId) ?? 0) + 1;
  seqs.set(sessionId, seq);
  const ring = rings.get(sessionId) ?? [];
  ring.push({ seq, type, data });
  if (ring.length > 600) ring.shift();
  rings.set(sessionId, ring);
  for (const w of subs.get(sessionId) ?? []) w(type, seq, data);
}

let summaryTimer = null;
const dirty = new Set();
function touch(s) {
  s.updatedAt = iso(new Date());
  const last = [...s.turns].reverse().find((t) => t.text);
  s.lastLine = (last?.text ?? '').replace(/\s+/g, ' ').slice(-100);
  s.turnCount = s.turns.length;
  dirty.add(s.id);
  if (!summaryTimer) summaryTimer = setTimeout(() => {
    summaryTimer = null;
    for (const id of dirty) { const x = sessions.get(id); if (x) for (const w of summarySubs) w('session', undefined, { session: summaryOf(x) }); }
    dirty.clear();
  }, 1000);
}

function setStatus(s, status) {
  s.status = status;
  emit(s.id, 'status', { sessionId: s.id, status });
  touch(s);
}

const REPLIES = {
  claude: '세션 화면을 SwiftUI로 나눴어요. 목록은 레포별 섹션, 대화는 LazyVStack으로 그리고, 도구 호출은 접히는 줄로 보여 줘요. 스트리밍 글자는 turnId 기준으로 이어 붙이고, 같은 id의 turn 이벤트가 오면 통째로 바꿔요. 마지막으로 빌드와 미리보기를 확인했어요.',
  codex: '코드를 읽어 보니 SSE 재연결 때 Last-Event-ID를 안 보내고 있어요. EventStream에 마지막 id를 저장하고 다시 붙을 때 헤더로 보내게 고쳤어요. 테스트 2개를 추가했고 모두 통과해요.',
  agy: '전체 구조를 훑어봤어요. 세션 상세를 80턴씩 끊어 읽으니 큰 대화도 빨라요. 다만 이미지 썸네일은 캐시가 없어서 스크롤할 때 다시 받아요 — URLCache 설정을 권해요.',
};

/** Streams one assistant answer into session `s` (deltas every TICK_MS, tool events along the way). */
function simulateRun(s, model, { text, onDone, extra, keepStatus, onStop, noTools } = {}) {
  const vendor = vendorOf(model);
  const full = text ?? REPLIES[vendor];
  const chunks = full.match(/.{1,14}/gsu) ?? [full];
  const turn = { id: tid('a'), role: 'assistant', model, vendor, text: '', at: iso(new Date()), status: 'running', tools: [], ...(extra ?? {}) };
  s.turns.push(turn);
  s.live = turn;
  if (s.status !== 'running') setStatus(s, 'running');
  emit(s.id, 'turn', { sessionId: s.id, turn: { ...turn, tools: [] } });
  let i = 0;
  const toolAt = { 2: tool(0, i), 5: tool(1, i + 1), 8: tool(2, i + 2) };
  const timer = setInterval(() => {
    if (s.stopRequested) {
      clearInterval(timer);
      s.stopRequested = false;
      turn.status = 'error';
      turn.text += '\n\n실행 오류: 사용자가 실행을 중지했어요.';
      for (const t of turn.tools) if (t.status === 'running') t.status = 'error';
      delete s.live;
      emit(s.id, 'turn', { sessionId: s.id, turn });
      setStatus(s, 'idle');
      s.queue = [];
      onStop?.();
      return;
    }
    if (toolAt[i] && !noTools) {
      const proto = toolAt[i];
      const { output: _o, ...start } = { ...proto, id: tid('tool'), status: 'running' };
      const t = start;
      turn.tools.push(t);
      emit(s.id, 'tool', { sessionId: s.id, turnId: turn.id, tool: { ...t } });
      setTimeout(() => {
        if (turn.status !== 'running') return;
        Object.assign(t, { status: 'done', output: proto.output });
        emit(s.id, 'tool', { sessionId: s.id, turnId: turn.id, tool: { ...t } });
      }, TICK_MS * 1.5);
    }
    if (i < chunks.length) {
      turn.text += chunks[i];
      emit(s.id, 'delta', { sessionId: s.id, turnId: turn.id, text: chunks[i] });
      touch(s);
      i++;
      return;
    }
    clearInterval(timer);
    turn.status = 'done';
    turn.at = iso(new Date());
    turn.diffStat = ' 2 files changed, 31 insertions(+), 7 deletions(-)';
    turn.usage = { inputTokens: 18432, outputTokens: 912, costUsd: 0.07, durationMs: chunks.length * TICK_MS };
    for (const t of turn.tools) t.status = 'done';
    delete s.live;
    emit(s.id, 'turn', { sessionId: s.id, turn });
    const next = s.queue?.shift();
    if (next) next();
    else { if (!keepStatus) setStatus(s, 'idle'); onDone?.(turn); }
  }, TICK_MS);
  return turn;
}

// ---------- collaboration harness (round 3): discuss / build / ship ----------
// Streams the same events the real server does: member turns (collabRole, to, agree), review turns, system notes for
// tests/PR, `event: collab` on every step change, and for ship an owner approval card (options dsc:<host>:<token>:merge|hold).
const handleOf = (m, members) => (members.filter((x) => vendorOf(x) === vendorOf(m)).length > 1 ? `@${m}` : `@${vendorOf(m)}`);
let collabCardHook = null;
/** ax-hq-mock.mjs registers how to open an app card (the approval card lands in the 결재 tab). */
export function setCollabCardHook(fn) { collabCardHook = fn; }

function emitCollab(s) {
  emit(s.id, 'collab', { sessionId: s.id, collab: s.collab });
  touch(s);
}
function stepBegin(s, stage, detail) {
  const c = s.collab;
  c.stage = stage;
  const at = iso(new Date());
  const i = c.steps.findIndex((x) => x.stage === stage && x.status === 'pending');
  const step = { stage, status: 'running', at, ...(detail ? { detail } : {}) };
  if (i >= 0) c.steps[i] = step;
  else { const p = c.steps.findIndex((x) => x.status === 'pending'); if (p >= 0) c.steps.splice(p, 0, step); else c.steps.push(step); }
  emitCollab(s);
}
function stepEnd(s, status, detail) {
  const step = [...s.collab.steps].reverse().find((x) => x.status === 'running');
  if (step) { step.status = status; step.at = iso(new Date()); if (detail) step.detail = detail; else delete step.detail; }
  emitCollab(s);
}
function collabFinish(s, status, detail) {
  const c = s.collab;
  c.status = status;
  c.detail = detail;
  for (const x of c.steps) {
    if (x.status === 'pending') x.status = 'skipped';
    else if (x.status === 'running' && !(status === 'needs_owner' && x.stage === 'approval')) x.status = status === 'done' ? 'done' : 'failed';
  }
  emitCollab(s);
}
class Stopped extends Error {}
const turnP = (s, model, text, extra) => new Promise((resolve, reject) => {
  if (s._collab?.stop) { reject(new Stopped()); return; }
  simulateRun(s, model, { text, extra, keepStatus: true, noTools: extra.collabRole === 'discuss' || extra.collabRole === 'summary', onDone: resolve, onStop: () => reject(new Stopped()) });
});
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
function note(s, role, text, status = 'done') {
  const t = { id: tid('s'), role: 'system', text, at: iso(new Date()), status, collabRole: role };
  s.turns.push(t);
  emit(s.id, 'turn', { sessionId: s.id, turn: t });
  touch(s);
}
async function reviewP(s, reviewer, implementer, review) {
  if (s._collab?.stop) throw new Stopped();
  const turn = { id: tid('r'), role: 'review', model: reviewer, vendor: vendorOf(reviewer), text: `${modelById(reviewer).label} 교차 검토 중…`, at: iso(new Date()), status: 'running', collabRole: 'review', to: [implementer] };
  s.turns.push(turn);
  s.live = turn;
  setStatus(s, 'reviewing');
  emit(s.id, 'turn', { sessionId: s.id, turn });
  await wait(2500);
  if (s._collab?.stop) { turn.status = 'error'; turn.text = '사용자가 실행을 중지했어요.'; delete s.live; emit(s.id, 'turn', { sessionId: s.id, turn }); throw new Stopped(); }
  Object.assign(turn, { status: 'done', text: review.summary, review, at: iso(new Date()) });
  delete s.live;
  emit(s.id, 'turn', { sessionId: s.id, turn });
  setStatus(s, 'running');
  return review;
}

async function runCollab(s, spec, task) {
  const c = s.collab;
  const [a, b] = spec.members;
  try {
    if (spec.kind === 'discuss') {
      let consensus = false;
      const latest = new Map();
      for (let round = 1; round <= spec.rounds && !consensus; round++) {
        c.round = round;
        stepBegin(s, 'discuss', `${round}라운드`);
        for (const m of spec.members) {
          const others = spec.members.filter((x) => x !== m);
          const agree = round > 1 || m !== a;
          const text = round === 1 && m === a
            ? `${others.map((x) => handleOf(x, spec.members)).join(' ')} 제 안은 이래요: 세션 목록은 레포별로 묶고, 스트림은 Last-Event-ID로 이어 붙여요. 재연결 때 스냅샷부터 다시 읽는 게 안전해요.`
            : `${handleOf(a, spec.members)} 좋아요, 그 안에 동의해요. ${round === 1 ? '다만 재연결 간격은 지수 백오프로 두면 좋겠어요.' : '백오프까지 넣으면 충분해요.'}`;
          const t = await turnP(s, m, text, { collabRole: 'discuss', to: others });
          t.agree = agree;
          emit(s.id, 'turn', { sessionId: s.id, turn: t });
          latest.set(m, t);
          if (spec.members.every((x) => latest.get(x)?.agree === true)) { consensus = true; break; }
        }
        stepEnd(s, 'done', consensus ? `${round}라운드 · 모두 동의` : `${round}라운드`);
      }
      stepBegin(s, 'summary');
      await turnP(s, a, '결론: 레포별 목록 + Last-Event-ID 재연결 + 지수 백오프로 가요. 이견 없음. 다음 할 일: 앱 EventStream 수정.', { collabRole: 'summary' });
      stepEnd(s, 'done');
      collabFinish(s, 'done', consensus ? `${c.round}라운드에서 모두 동의했어요.` : '합의하지 못했어요.');
      return;
    }
    stepBegin(s, 'implement');
    await turnP(s, a, '구현했어요. src/payments/retry.ts에 지수 백오프를 넣고 tests/payments.test.ts에 테스트 3개를 추가했어요.', { collabRole: 'implement', to: [b] });
    stepEnd(s, 'done');
    const reviews = [
      { verdict: 'changes_requested', summary: '재시도는 좋아졌지만 멱등성 키가 빠졌어요.', issues: [{ severity: 'high', file: 'src/payments/retry.ts', detail: '같은 결제를 두 번 청구할 수 있어요. Idempotency-Key를 넣어 주세요.' }] },
      { verdict: 'approved', summary: '멱등성 키까지 들어가서 승인해요.', issues: [] },
    ];
    for (let k = 0; k < reviews.length; k++) {
      c.round = k + 1;
      stepBegin(s, 'review', `${c.round}차 검토`);
      const rv = await reviewP(s, b, a, reviews[k]);
      stepEnd(s, 'done', `${c.round}차 · ${rv.verdict === 'approved' ? '승인' : '수정 요청'}${rv.issues.length ? ` · 지적 ${rv.issues.length}건` : ''}`);
      if (rv.verdict === 'approved') break;
      if (spec.maxFixes < 1) { collabFinish(s, 'needs_owner', `${spec.maxFixes}번 고친 뒤에도 승인되지 않았어요. 검토 의견을 보고 정해 주세요.`); return; }
      stepBegin(s, 'fix', `1/${spec.maxFixes}번째 수정`);
      await turnP(s, a, 'Idempotency-Key 헤더를 넣고 같은 키 재요청은 첫 결과를 돌려주게 고쳤어요.', { collabRole: 'fix', to: [b] });
      stepEnd(s, 'done', `1/${spec.maxFixes}번째 수정`);
    }
    if (spec.kind === 'build') { collabFinish(s, 'done', `${modelById(b).label}가 승인했어요.`); return; }
    const cmd = spec.testCommand || 'pnpm test';
    stepBegin(s, 'test', cmd);
    await wait(2000);
    stepEnd(s, 'failed', `실패(종료 코드 1) · ${cmd}`);
    note(s, 'test', `테스트 실패(종료 코드 1): \`${cmd}\`\n\nFAIL tests/payments.test.ts > retries with jitter\nexpected 3 got 4`, 'error');
    stepBegin(s, 'fix', `테스트 수정 1/${spec.maxFixes}`);
    await turnP(s, a, '지터 계산이 한 번 더 도는 경계 조건을 고쳤어요.', { collabRole: 'fix' });
    stepEnd(s, 'done', `테스트 수정 1/${spec.maxFixes}`);
    stepBegin(s, 'test', cmd);
    await wait(2000);
    stepEnd(s, 'done', `통과 · ${cmd}`);
    note(s, 'test', `테스트 통과: \`${cmd}\`\n\n Test Files  14 passed (14)\n      Tests  212 passed (212)`);
    c.round += 1;
    stepBegin(s, 'review', `${c.round}차 검토`);
    await reviewP(s, b, a, { verdict: 'approved', summary: '테스트 수정까지 확인했어요. 승인해요.', issues: [] });
    stepEnd(s, 'done', `${c.round}차 · 승인`);
    if (s._collab?.stop) throw new Stopped();
    stepBegin(s, 'commit');
    await wait(800);
    const branch = `ax/payment-retry-${randomBytes(2).toString('hex')}`;
    c.branch = branch;
    stepEnd(s, 'done', `${branch} · ${randomBytes(4).toString('hex').slice(0, 7)}`);
    stepBegin(s, 'pr');
    await wait(1500);
    const prNumber = 300 + Math.floor(Math.random() * 600);
    c.prNumber = prNumber;
    c.prUrl = `https://github.com/acme/${s.repoName}/pull/${prNumber}`;
    stepEnd(s, 'done', `#${prNumber} → main`);
    note(s, 'ship', `PR을 열었어요: ${c.prUrl}\n브랜치 ${branch} → main. 주인 승인 카드에서 merge를 골라야 머지돼요.`);
    const token = randomBytes(12).toString('hex');
    c.cardId = `dsc:${s.host}:${token}`;
    s._collab.token = token;
    stepBegin(s, 'approval', '주인 승인 카드를 기다려요 (merge / 보류)');
    c.status = 'needs_owner';
    c.detail = 'PR을 열었어요. 승인 카드에서 merge 또는 보류를 골라 주세요.';
    emitCollab(s);
    setStatus(s, 'idle');
    collabCardHook?.({
      summary: `PR 머지 승인: ${c.title}`,
      note: `${s.repoName} · ${branch} · PR #${prNumber}\n구현 ${modelById(a).label} · 검토 ${modelById(b).label}: 1차 수정 요청 → 2차 승인 → 3차 승인 · 테스트 통과 (${cmd})\n${c.prUrl}\nmerge를 고르면 이 PR을 머지해요(gh pr merge --merge). 보류하면 PR은 열어 둬요.`,
      options: [{ id: `${c.cardId}:merge`, label: 'merge', tone: 'primary' }, { id: `${c.cardId}:hold`, label: '보류', tone: 'neutral' }],
    });
    return;
  } catch (e) {
    if (!(e instanceof Stopped)) throw e;
    collabFinish(s, 'stopped', '중지했어요.');
  } finally {
    if (s.status !== 'idle') setStatus(s, 'idle');
  }
}

/** The owner's answer on the approval card (option id dsc:<host>:<token>:merge|hold). */
export function collabCardAnswer(optionId) {
  const m = /^dsc:([a-z0-9-]+):([0-9a-f]{24}):(merge|hold)$/.exec(optionId);
  if (!m) return null;
  const s = [...sessions.values()].find((x) => x._collab?.token === m[2]);
  if (!s) return { ok: false, text: '이 승인 카드의 작업을 찾지 못했어요.' };
  const c = s.collab;
  if (s._collab.decided) return { ok: false, text: '이미 처리했어요.' };
  if (c.status === 'stopped') return { ok: false, text: '중지된 작업이라 머지하지 않았어요. PR은 열려 있어요.' };
  s._collab.decided = m[3];
  const step = c.steps.find((x) => x.stage === 'approval' && x.status === 'running');
  const at = iso(new Date());
  if (m[3] === 'hold') {
    if (step) Object.assign(step, { status: 'skipped', detail: '보류 — PR은 열어 뒀어요.', at });
    c.status = 'done';
    c.detail = '보류했어요. PR은 열려 있어요.';
    emitCollab(s);
    note(s, 'ship', `주인이 보류했어요. PR은 열어 뒀어요: ${c.prUrl}`);
    return { ok: true, text: `⏸ 보류했어요. PR #${c.prNumber}은 열어 뒀어요.` };
  }
  if (step) Object.assign(step, { status: 'done', detail: '주인이 merge를 골랐어요.', at });
  c.steps.push({ stage: 'merged', status: 'done', at, detail: `#${c.prNumber} 머지` });
  c.stage = 'merged';
  c.status = 'done';
  c.detail = `PR #${c.prNumber}을 머지했어요.`;
  emitCollab(s);
  note(s, 'ship', `주인 승인으로 PR을 머지했어요: ${c.prUrl}`);
  return { ok: true, text: `✅ PR #${c.prNumber}을 머지했어요.` };
}

function startCollab(s, b) {
  const raw = b.collab;
  const kind = raw?.kind;
  if (!['discuss', 'build', 'ship'].includes(kind)) return err(400, 'invalid_input', '협업 종류는 discuss, build, ship 중 하나예요.');
  const members = [...new Set((Array.isArray(raw.members) ? raw.members : []).filter((x) => models.some((m) => m.id === x)))].slice(0, 4);
  if (members.length < 2) return err(400, 'invalid_input', '함께할 모델을 두 개 이상 골라 주세요.');
  if (kind !== 'discuss' && vendorOf(members[0]) === vendorOf(members[1])) return err(400, 'same_vendor', '검토는 구현한 모델과 다른 회사 모델이 해야 해요. 두 번째 모델을 다른 회사(claude / codex / agy)로 골라 주세요.');
  if (typeof raw.testCommand === 'string' && raw.testCommand.trim()) {
    const words = raw.testCommand.trim().split(/\s+/);
    const runners = ['pnpm', 'npm', 'yarn', 'bun', 'npx', 'node', 'deno', 'vitest', 'jest', 'tsc', 'make', 'swift', 'xcodebuild', 'cargo', 'go', 'python', 'python3', 'pytest', 'uv', 'poetry', 'tox', 'gradle', './gradlew', 'mvn', './mvnw', 'flutter', 'dart', 'bundle', 'rake', 'rspec', 'mix', 'dotnet', 'ctest'];
    const banned = ['git', 'gh', 'push', 'merge', 'publish', 'deploy', 'release', 'sudo', 'rm', 'curl', 'wget', 'ssh', 'scp'];
    if (!/^[A-Za-z0-9 ._:/=@+,-]{1,200}$/.test(raw.testCommand.trim()) || !runners.includes(words[0]) || words.some((w) => banned.includes(w.toLowerCase()))) {
      return err(400, 'invalid_input', '테스트 명령은 pnpm / npm / swift / cargo 같은 테스트 도구로 시작하고 영문·숫자와 . _ : / = @ + , - 만 쓸 수 있어요(셸 기호, git·gh·push는 안 돼요).');
    }
  }
  const clamp = (v, d, lo, hi) => (typeof v === 'number' && Number.isFinite(v) ? Math.min(hi, Math.max(lo, Math.round(v))) : d);
  const spec = { kind, members, rounds: clamp(raw.rounds, 3, 1, 6), maxFixes: clamp(raw.maxFixes, 2, 0, 5), testCommand: typeof raw.testCommand === 'string' ? raw.testCommand.trim() : '' };
  const task = String(b.prompt ?? '').trim();
  const stages = kind === 'discuss' ? [...Array(spec.rounds).fill('discuss'), 'summary'] : kind === 'build' ? ['implement', 'review'] : ['implement', 'review', 'test', 'commit', 'pr', 'approval'];
  s.collab = { kind, members, status: 'running', round: 0, stage: stages[0], steps: stages.map((stage) => ({ stage, status: 'pending' })), title: String(raw.title ?? task).replace(/\s+/g, ' ').slice(0, 72) };
  s._collab = {};
  s.participants = [...new Set([...s.participants, ...members])];
  const u = { id: tid('u'), role: 'user', text: task, at: iso(new Date()), status: 'done', to: members };
  s.turns.push(u);
  emit(s.id, 'turn', { sessionId: s.id, turn: u });
  setStatus(s, 'running');
  emitCollab(s);
  void runCollab(s, spec, task).catch((e) => console.error('[mock] collab failed', e));
  return null;
}

function runTargets(s, targets, mode, done) {
  s.queue = [];
  let prev;
  const steps = targets.map((m, k) => () => {
    const relayText = mode === 'relay' && prev ? `${modelById(m).label}: 앞 단계 답을 검토했어요. ${REPLIES[vendorOf(m)]}` : undefined;
    prev = simulateRun(s, m, { ...(relayText ? { text: relayText } : {}), ...(k === targets.length - 1 ? { onDone: done } : {}) });
  });
  const [first, ...rest] = steps;
  s.queue = rest;
  first();
}

// the session that keeps running: answer, pause 3 s, a new owner line, answer again …
(function liveLoop() {
  const s = sessions.get('devmac/studio:live00001');
  const cycle = () => {
    const u = { id: tid('u'), role: 'user', text: ['도구 호출 접기 넣어 줘', '@codex 재연결 로직 봐 줘', '이미지 썸네일 캐시도 부탁해'][s.turns.length % 3], at: iso(new Date()), status: 'done' };
    s.turns.push(u);
    emit(s.id, 'turn', { sessionId: s.id, turn: u });
    const model = u.text.includes('@codex') ? 'codex:gpt-6-astra' : 'claude:opus';
    simulateRun(s, model, { onDone: () => setTimeout(cycle, 3000) });
  };
  setTimeout(cycle, 1000);
})();

// ---------- attachments ----------
const attachments = new Map();
// a tiny PNG for the sample image turn
attachments.set('att-sample-0000001', { contentType: 'image/png', name: '목록 화면.png', bytes: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64') });

// ---------- previews ----------
const SIM_UDID = '6E0F3B2A-1C2D-4E5F-8A9B-0C1D2E3F4A5B';
const simulators = [{ host: 'devmac', udid: SIM_UDID, name: 'iPhone 17 Pro', runtime: 'iOS 26.1', state: 'Booted' }];
const web = [
  { host: 'devmac', port: 5173, url: 'dev/web/devmac/5173/', title: 'AX 개발 탭 미리보기' },
  { host: 'server', port: 3000, url: 'dev/web/server/3000/', title: 'ax-hq 대시보드' },
];
// two small JPEG frames (196×426) so the app sees the picture change
const SIM_FRAMES = [
  Buffer.from('/9j/4AAQSkZJRgABAQAASABIAAD/4QBMRXhpZgAATU0AKgAAAAgAAYdpAAQAAAABAAAAGgAAAAAAA6ABAAMAAAABAAEAAKACAAQAAAABAAAAxKADAAQAAAABAAABqgAAAAD/7QA4UGhvdG9zaG9wIDMuMAA4QklNBAQAAAAAAAA4QklNBCUAAAAAABDUHYzZjwCyBOmACZjs+EJ+/8AAEQgBqgDEAwEiAAIRAQMRAf/EAB8AAAEFAQEBAQEBAAAAAAAAAAABAgMEBQYHCAkKC//EALUQAAIBAwMCBAMFBQQEAAABfQECAwAEEQUSITFBBhNRYQcicRQygZGhCCNCscEVUtHwJDNicoIJChYXGBkaJSYnKCkqNDU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6g4SFhoeIiYqSk5SVlpeYmZqio6Slpqeoqaqys7S1tre4ubrCw8TFxsfIycrS09TV1tfY2drh4uPk5ebn6Onq8fLz9PX29/j5+v/EAB8BAAMBAQEBAQEBAQEAAAAAAAABAgMEBQYHCAkKC//EALURAAIBAgQEAwQHBQQEAAECdwABAgMRBAUhMQYSQVEHYXETIjKBCBRCkaGxwQkjM1LwFWJy0QoWJDThJfEXGBkaJicoKSo1Njc4OTpDREVGR0hJSlNUVVZXWFlaY2RlZmdoaWpzdHV2d3h5eoKDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uLj5OXm5+jp6vLz9PX29/j5+v/bAEMABAQEBAQEBgQEBgkGBgYJDAkJCQkMDwwMDAwMDxIPDw8PDw8SEhISEhISEhUVFRUVFRkZGRkZHBwcHBwcHBwcHP/bAEMBBAUFBwcHDAcHDB0UEBQdHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHR0dHf/dAAQADf/aAAwDAQACEQMRAD8A+9KKKKoAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigD/9D70oooqgCiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKAP/0fvSiovN9qPN9qoCWiovN9qPN9qAJaKi832o832oAloqLzfajzfagCWiovN9qPN9qAJaKi832o832oAloqLzfajzfagCWiovN9qPN9qAJaKi832o832oAloqLzfajzfagCWiovN9qPN9qAJaKi832o832oAloqLzfajzfagD/9L7qoooqgCivm//AIaC/wCoB/5Nf/aaP+Ggv+oB/wCTX/2mvq/9U83/AOfP/k0f8z5v/WXLP+fv4S/yPpCivm//AIaC/wCoB/5Nf/aaP+Ggv+oB/wCTX/2mj/VPN/8Anz/5NH/MP9Zcs/5+/hL/ACPpCivm/wD4aC/6gH/k1/8AaaP+Ggv+oB/5Nf8A2mj/AFTzf/nz/wCTR/zD/WXLP+fv4S/yPpCivm//AIaC/wCoB/5Nf/aaP+Ggv+oB/wCTX/2mj/VPN/8Anz/5NH/MP9Zcs/5+/hL/ACPpCivm/wD4aC/6gH/k1/8AaaP+Ggv+oB/5Nf8A2mj/AFTzf/nz/wCTR/zD/WXLP+fv4S/yPpCivm//AIaC/wCoB/5Nf/aaP+Ggv+oB/wCTX/2mj/VPN/8Anz/5NH/MP9Zcs/5+/hL/ACPpCivm/wD4aC/6gH/k1/8AaaP+Ggv+oB/5Nf8A2mj/AFTzf/nz/wCTR/zD/WXLP+fv4S/yPpCivm//AIaC/wCoB/5Nf/aaP+Ggv+oB/wCTX/2mj/VPN/8Anz/5NH/MP9Zcs/5+/hL/ACPpCivm/wD4aC/6gH/k1/8AaaP+Ggv+oB/5Nf8A2mj/AFTzf/nz/wCTR/zD/WXLP+fv4S/yPpCivm//AIaC/wCoB/5Nf/aaP+Ggv+oB/wCTX/2mj/VPN/8Anz/5NH/MP9Zcs/5+/hL/ACPpCivN/h98Qf8AhO/t/wDoH2H7D5X/AC183d5u/wD2ExjZ75zXpFfP4vCVsLWlQrxtJbrR7q/TTY9vDYmliKSrUXeL2f4dQooorkOk/9P7qoooqgPzfooor+rD+bwooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigD6Q/Z9/wCY/wD9uv8A7Wr6Qr5v/Z9/5j//AG6/+1q+kK/n7iz/AJG9b/t3/wBJiftnDX/IspfP/wBKYUUUV8ofSH//1PuqiiiqA/N+iiiv6sP5vCiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKAPpD9n3/AJj/AP26/wDtavpCvm/9n3/mP/8Abr/7Wr6Qr+fuLP8Akb1v+3f/AEmJ+2cNf8iyl8//AEphRRRXyh9If//V+6qKKKoD5v8A+Gff+o//AOSv/wBuo/4Z9/6j/wD5K/8A26vpCivq/wDWzN/+f3/ksf8AI+b/ANWss/59fjL/ADPm/wD4Z9/6j/8A5K//AG6j/hn3/qP/APkr/wDbq+kKKP8AWzN/+f3/AJLH/IP9Wss/59fjL/M+b/8Ahn3/AKj/AP5K/wD26j/hn3/qP/8Akr/9ur6Qoo/1szf/AJ/f+Sx/yD/VrLP+fX4y/wAz5v8A+Gff+o//AOSv/wBuo/4Z9/6j/wD5K/8A26vpCij/AFszf/n9/wCSx/yD/VrLP+fX4y/zPm//AIZ9/wCo/wD+Sv8A9uo/4Z9/6j//AJK//bq+kKKP9bM3/wCf3/ksf8g/1ayz/n1+Mv8AM+b/APhn3/qP/wDkr/8AbqP+Gff+o/8A+Sv/ANur6Qoo/wBbM3/5/f8Aksf8g/1ayz/n1+Mv8z5v/wCGff8AqP8A/kr/APbqP+Gff+o//wCSv/26vpCij/WzN/8An9/5LH/IP9Wss/59fjL/ADPm/wD4Z9/6j/8A5K//AG6j/hn3/qP/APkr/wDbq+kKKP8AWzN/+f3/AJLH/IP9Wss/59fjL/M+b/8Ahn3/AKj/AP5K/wD26j/hn3/qP/8Akr/9ur6Qoo/1szf/AJ/f+Sx/yD/VrLP+fX4y/wAz5v8A+Gff+o//AOSv/wBuo/4Z9/6j/wD5K/8A26vpCij/AFszf/n9/wCSx/yD/VrLP+fX4y/zPN/h98Pv+EE+3/6f9u+3eV/yy8rb5W//AG3znf7YxXpFFFfP4vF1sVWlXryvJ7vRbK3TTY9vDYalh6So0VaK2X49QooorkOk/9b7qoooqgCitSvMv+Fx/Dj/AKC//kvcf/G63o4etWv7KDlbsm/yE2ludzRXDf8AC4/hx/0F/wDyXuP/AI3R/wALj+HH/QX/APJe4/8AjddH9nYz/nzL/wABf+QuePc7miuG/wCFx/Dj/oL/APkvcf8AxuvTa562HrUbe1g437pr8xpp7GXRWpRXPcZl0VqUUXAy6K1KKLgZdFalFFwMuitSii4GXRWpRRcDLorUoouBl0Vauf4fxqrTAKKKKAP/1/uqiiiqA1K/Muv00r8y6++4R/5f/wDbv/txzV+gUUUV+gHMFfppX5l1+mlfn/F3/Lj/ALe/9tOmh1Ciiivz86QooooAKKKKACiiigAooooAKKKKACiiigCrc/w/jVWrVz/D+NVapAFFFFAH/9D7qoooqgNSvzLr9NK8y/4U58OP+gR/5MXH/wAcr6bIs1o4H2ntU3zW2t0v3a7mNSDlax8MUV9z/wDCnPhx/wBAj/yYuP8A45R/wpz4cf8AQI/8mLj/AOOV9R/rXg/5Jfcv8zL2Mj4Yr9NK8y/4U58OP+gR/wCTFx/8cr02vl89zWjjvZ+yTXLfe3W3Zvsa04ON7hRRRXy5sFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAVbn+H8aq1auf4fxqrVIAooooA//0fuqiiiqAKKl8mX+7+tHky/3f1oAioqXyZf7v60eTL/d/WgCKipfJl/u/rR5Mv8Ad/WgCKipfJl/u/rR5Mv939aAIqKl8mX+7+tHky/3f1oAioqXyZf7v60eTL/d/WgCKipfJl/u/rR5Mv8Ad/WgCKipfJl/u/rR5Mv939aAIqKl8mX+7+tHky/3f1oAioqXyZf7v60eTL/d/WgCKinsjJjcMZplABRRRQB//9L7qoooqgNSvmX/AIaL/wCpe/8AJv8A+019NV+ZdfXcOZfh8X7X6xG9rW1a3v2a7GFWTVrH01/w0X/1L3/k3/8AaaP+Gi/+pe/8m/8A7TXzLRX2H+r2Xf8APr8Zf5mPtZdz6a/4aL/6l7/yb/8AtNfTVfmXX6aV8fxHl+Hwnsvq8bXvfVva3dvubUpN3uFFFFfHm4UUUUAFFFFABRRRQAUUUUAFFFFABRRRQBVuf4fxqrVq5/h/GqtUgCiiigD/0/uqiiiqA1K/Muv00r8y6++4R/5f/wDbv/txzV+gUUUV+gHMFfppX5l1+mlfn/F3/Lj/ALe/9tOmh1Ciiivz86QooooAKKKKACiiigAooooAKKKKACiiigCrc/w/jVWrVz/D+NVapAFFFFAH/9T7qoooqgL/AJ0X979KPOi/vfpVCilYC/50X979KPOi/vfpVCiiwF/zov736UedF/e/SqFFFgL/AJ0X979KPOi/vfpVCiiwF/zov736UedF/e/SqFFFgL/nRf3v0o86L+9+lUKKLAX/ADov736UedF/e/SqFFFgL/nRf3v0o86L+9+lUKKLAX/Oi/vfpR50X979KoUUWAv+dF/e/Sjzov736VQoosBYndX27TnGar0UUwCiiigD/9X7qoooqgLX2b/a/Sj7N/tfpVqvhj/hcfxH/wCgv/5L2/8A8br18uyqtjuf2TS5bb3637J9iJTUdz7d+zf7X6UfZv8Aa/SviL/hcfxH/wCgv/5L2/8A8bo/4XH8R/8AoL/+S9v/APG69j/VXGfzx+9/5Gfton279m/2v0o+zf7X6V8Rf8Lj+I//AEF//Je3/wDjdfc9ePmOVVsDye1afNfa/S3dLuaRmpbFX7N/tfpR9m/2v0q1RXj3LKv2b/a/Sj7N/tfpVqii4FX7N/tfpR9m/wBr9KtUUXAq/Zv9r9KPs3+1+lWqKLgVfs3+1+lH2b/a/SrVFFwKv2b/AGv0o+zf7X6VaoouBV+zf7X6UfZv9r9KtUUXAoSxeXjnOaiq1c/w/jVWmAUUUUAf/9b7qoooqgNSvzLr9NK/MuvvuEf+X/8A27/7cc1foFFFFfoBzBX6aV+ZdfppX5/xd/y4/wC3v/bTpodQooor8/OkKKKKACiiigAooooAKKKKACiiigAooooAq3P8P41Vq1c/w/jVWqQBRRRQB//X+6qKKKoDUr4Y/wCFOfEf/oEf+TFv/wDHK+3ftP8As/rR9p/2f1r18uzWtgef2ST5rb36X7NdyJQUtz4i/wCFOfEf/oEf+TFv/wDHKP8AhTnxH/6BH/kxb/8Axyvt37T/ALP60faf9n9a9j/WrGfyR+5/5mfsYnxF/wAKc+I//QI/8mLf/wCOV9z1V+0/7P60faf9n9a8fMc1rY7k9qkuW+1+tu7fY0jBR2LVFVftP+z+tH2n/Z/WvHsWWqKq/af9n9aPtP8As/rRYC1RVX7T/s/rR9p/2f1osBaoqr9p/wBn9aPtP+z+tFgLVFVftP8As/rR9p/2f1osBaoqr9p/2f1o+0/7P60WAtUVV+0/7P60faf9n9aLAFz/AA/jVWpZZfMxxjFRUwCiiigD/9D7qoooqgCir/kxf3f1o8mL+7+tK4FCir/kxf3f1o8mL+7+tFwKFFX/ACYv7v60eTF/d/Wi4FCir/kxf3f1o8mL+7+tFwKFFX/Ji/u/rR5MX939aLgUKKv+TF/d/WjyYv7v60XAoUVf8mL+7+tHkxf3f1ouBQoq/wCTF/d/WjyYv7v60XAoUVf8mL+7+tHkxf3f1ouBQoq/5MX939aPJi/u/rRcChRVidFTbtGM5qvTAKKKKAP/0fuqiiiqA1K/Muv00r8y6++4R/5f/wDbv/txzV+gUUUV+gHMFfppX5l1+mlfn/F3/Lj/ALe/9tOmh1Ciiivz86QooooAKKKKACiiigAooooAKKKKACiiigCrc/w/jVWrVz/D+NVapAFFFFAH/9L7qoooqgNSvzLr9NK+Zf8AhnT/AKmH/wAlP/t1fXcOZhh8J7X6xK17W0b2v2T7mFWLdrHzLRX01/wzp/1MP/kp/wDbqP8AhnT/AKmH/wAlP/t1fYf6w5d/z9/CX+Rj7KXY+Za/TSvmX/hnT/qYf/JT/wC3V9NV8fxHmGHxfsvq8r2vfRre3dLsbUotXuFFFFfHm4UUUUAFFFFABRRRQAUUUUAFFFFABRRRQBVuf4fxqrVq5/h/GqtUgCiiigD/0/uqiiiqAl86X+9+lHnS/wB79KiooAl86X+9+lHnS/3v0qKigCXzpf736UedL/e/SoqKAJfOl/vfpR50v979KiooAl86X+9+lHnS/wB79KiooAl86X+9+lHnS/3v0qKigCXzpf736UedL/e/SoqKAJfOl/vfpR50v979KiooAl86X+9+lHnS/wB79KiooAl86X+9+lHnS/3v0qKigB7Oz43HOKZRRQAUUUUAf//U+6qKKKoDUrzL/hcfw4/6C/8A5L3H/wAbr02vzLr6bIsqo472ntW1y22t1v3T7GNSbjax9z/8Lj+HH/QX/wDJe4/+N0f8Lj+HH/QX/wDJe4/+N18MUV9R/qpg/wCeX3r/ACMvbSPuf/hcfw4/6C//AJL3H/xuvTa/Muv00r5fPcqo4H2fsm3zX3t0t2S7mtOble4UUUV8ubBRRRQAUUUUAFFFFABRRRQAUUUUAFFFFAFW5/h/GqtWrn+H8aq1SAKKKKAP/9X7qop200bTVAaVfmXX6Y+anrXwx/wqH4if9An/AMj2/wD8cr7bhbE0aPtvazUb8u7S79znrJu1jzWivSv+FQ/ET/oE/wDke3/+OUf8Kh+In/QJ/wDI9v8A/HK+4/tHB/8AP6P/AIEv8zn5JdjzWv00r4V/4VD8RP8AoE/+R7f/AOOV9z+anrXw/FOJo1vY+ympW5tmn27HRRTV7j6KZ5qetHmp618OdA+imeanrR5qetAD6KZ5qetHmp60APopnmp60eanrQA+imeanrR5qetAD6KZ5qetHmp60APopnmp60eanrQBBc/w/jVWrM5D7dvOM1BtNUA2inbTRtNAH//W+8KKKKoAooooAKKKKACiiigAorzb4h/EP/hA/wCz/wDiX/bvt3m/8tfK2+Vs/wBh853+2MV5r/w0L/1AP/Jr/wC019BhOHsxxVGNehSvF7O8Vs7dXfc8TE55gcPVdGtUtJbqz9eiPpOivmz/AIaF/wCoB/5Nf/aaP+Ghf+oB/wCTX/2muv8A1Tzf/nz/AOTR/wAzm/1lyz/n7+Ev8j6Tor5s/wCGhf8AqAf+TX/2mj/hoX/qAf8Ak1/9po/1Tzf/AJ8/+TR/zD/WXLP+fv4S/wAj6Tor5s/4aF/6gH/k1/8AaaP+Ghf+oB/5Nf8A2mj/AFTzf/nz/wCTR/zD/WXLP+fv4S/yPpOiiivlD6QKKKKACiiigAooooAKKKKAP//X+8KKKKoAooooAKKKKACiiigD5s/aF/5gH/b1/wC0a+bK+k/2hf8AmAf9vX/tGvmyv6B4T/5FFH/t7/0qR+J8S/8AIzq/L/0lBRRRX1Z82FFFFABRRRQB+k1FFFfymf0gFFFFABRRRQAUUUUAFFFFAH//0PvCiiiqAKKKKACiiigAooooA+bP2hf+YB/29f8AtGvmyvt34h/Dz/hPP7P/AOJh9h+w+b/yy83d5uz/AG0xjZ75zXmv/DPX/Uf/APJX/wC3V+w8PcQ5dhcupUK9W0le6tJ7yb6K2x+XZ5keOxGOqVqNO8XazuuyXVnzZRX0n/wz1/1H/wDyV/8At1H/AAz1/wBR/wD8lf8A7dX0H+tmUf8AP7/yWX+R4n+rWZ/8+vxj/mfNlFfSf/DPX/Uf/wDJX/7dR/wz1/1H/wDyV/8At1H+tmUf8/v/ACWX+Qf6tZn/AM+vxj/mfNlFfSf/AAz1/wBR/wD8lf8A7dR/wz1/1H//ACV/+3Uf62ZR/wA/v/JZf5B/q1mf/Pr8Y/5n0nRRRX8/H7YFFFFABRRRQAUUUUAFFFFAH//R+8KKKKoAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigD/9k=', 'base64'),
  Buffer.from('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', 'base64'),
];
const webSessions = new Map();

function webPage(host, port, p) {
  const prefix = `/m/v1/app/dev/web/${host}/${port}/`;
  if (p === '/app.css') return { type: 'text/css', body: 'body{font-family:-apple-system,sans-serif;margin:0;padding:24px;background:#f5f5f7}h1{font-size:22px}.card{background:#fff;border-radius:14px;padding:16px;margin:12px 0;box-shadow:0 1px 3px #0001}' };
  if (p === '/app.js') return { type: 'text/javascript', body: "setInterval(()=>{document.getElementById('clock').textContent=new Date().toLocaleTimeString('ko-KR')},1000);fetch('api/status').then(r=>r.json()).then(j=>{document.getElementById('api').textContent=j.message})" };
  if (p === '/api/status') return { type: 'application/json', body: JSON.stringify({ ok: true, message: `${host}:${port} 개발 서버가 응답했어요` }) };
  if (p === '/' || p === '/index.html') {
    return { type: 'text/html; charset=utf-8', body: `<!doctype html><html><head><base href="${prefix}"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${web.find((w) => w.port === port)?.title ?? '미리보기'}</title><link rel="stylesheet" href="${prefix}app.css"></head><body><h1>${host === 'devmac' ? '개발 맥' : '서버 맥'} · localhost:${port}</h1><div class="card">지금 시각 <b id="clock">…</b></div><div class="card" id="api">API 확인 중…</div><div class="card"><a href="${prefix}about">다른 페이지</a></div><script src="${prefix}app.js"></script></body></html>` };
  }
  return { type: 'text/html; charset=utf-8', body: `<!doctype html><html><head><base href="${prefix}"><title>about</title></head><body style="font-family:-apple-system;padding:24px"><h2>${p}</h2><p>프록시를 거친 하위 페이지예요.</p><a href="${prefix}">처음으로</a></body></html>` };
}

/** true when a dev/web request carries a cookie the mock handed out for exactly that prefix. */
export function webCookieOk(req, path) {
  const m = /^dev\/web\/([a-z0-9-]+)\/(\d+)\//.exec(path.endsWith('/') ? path : `${path}/`);
  const c = /(?:^|;\s*)ax_web=([A-Za-z0-9_-]+)/.exec(req.headers.cookie ?? '');
  if (!m || !c) return false;
  const s = webSessions.get(c[1]);
  return !!s && s.expiresAt > Date.now() && s.prefix === `/m/v1/app/dev/web/${m[1]}/${m[2]}/`;
}

// ---------- PRs / diff ----------
const prItem = (number, title, head, state, checks, extra = {}) => {
  const items = checks.map(([name, st]) => ({ name, state: st, url: `https://github.com/acme/ax-hq/actions/runs/${number}${name.length}` }));
  const count = (st) => items.filter((x) => x.state === st).length;
  return {
    number, title, state, isDraft: false, url: `https://github.com/acme/ax-hq/pull/${number}`, headRefName: head, baseRefName: 'main', author: 'me',
    reviewDecision: state === 'MERGED' ? 'APPROVED' : 'REVIEW_REQUIRED', mergeable: state === 'OPEN' ? 'MERGEABLE' : 'UNKNOWN', updatedAt: iso(ago(number % 50 * 13)),
    additions: number * 3 % 400, deletions: number * 7 % 120,
    checks: { state: count('failure') ? 'failure' : count('pending') ? 'pending' : items.length ? 'success' : 'none', passed: count('success'), failed: count('failure'), pending: count('pending'), items },
    ...extra,
  };
};
const PRS = [
  prItem(160, '세션 목록 페이지네이션', 'me/session-paging', 'OPEN', [['typecheck', 'success'], ['vitest', 'success'], ['lint', 'success']]),
  prItem(158, 'devstudio v2 서버', 'me/devstudio-v2', 'OPEN', [['typecheck', 'success'], ['vitest', 'pending'], ['scenarios', 'pending']]),
  prItem(157, 'SSE 재연결 Last-Event-ID', 'fix/sse-reconnect', 'OPEN', [['typecheck', 'success'], ['vitest', 'failure'], ['lint', 'success']], { isDraft: true }),
  prItem(151, '결재 카드 만료 표시', 'fix/card-expiry', 'MERGED', [['typecheck', 'success'], ['vitest', 'success']]),
  prItem(149, '오래된 실험 정리', 'chore/cleanup', 'CLOSED', []),
];

const PATCH = `diff --git a/src/payments/retry.ts b/src/payments/retry.ts
index 3b1c2d4..8e9f0a1 100644
--- a/src/payments/retry.ts
+++ b/src/payments/retry.ts
@@ -12,9 +12,14 @@ export async function chargeWithRetry(req: ChargeRequest) {
-  const retry = 0;
-  for (let n = 0; n < 3; n++) {
-    await sleep(retry);
+  // 지수 백오프: 0.5s, 1s, 2s (+지터)
+  for (let n = 0; n < 3; n++) {
+    await sleep(backoff(n));
     const res = await gateway.charge(req);
     if (res.ok) return res;
+    if (!isRetryable(res.code)) return res;
   }
 }
+
+const backoff = (n: number) => 500 * 2 ** n + Math.floor(Math.random() * 100);
diff --git a/tests/payments.test.ts b/tests/payments.test.ts
new file mode 100644
--- /dev/null
+++ b/tests/payments.test.ts
@@ -0,0 +1,8 @@
+import { describe, expect, it } from 'vitest';
+import { chargeWithRetry } from '../src/payments/retry.js';
+
+describe('chargeWithRetry', () => {
+  it('재시도할 수 없는 오류는 바로 돌려줘요', async () => {
+    expect(await chargeWithRetry(fakeReq('card_declined'))).toMatchObject({ ok: false });
+  });
+});
`;

function diffFor() {
  return {
    stat: ' src/payments/retry.ts | 13 +++++++++----\n tests/payments.test.ts |  8 ++++++++\n notes.md               |  0\n 3 files changed, 17 insertions(+), 4 deletions(-)',
    files: [
      { path: 'src/payments/retry.ts', status: 'M', additions: 9, deletions: 4 },
      { path: 'tests/payments.test.ts', status: 'A', additions: 8, deletions: 0 },
      { path: 'notes.md', status: '?', additions: 0, deletions: 0 },
    ],
    patch: PATCH,
    truncated: false,
  };
}

// ---------- reads ----------
function listView(q, v2) {
  const needle = (q.get('q') ?? '').toLocaleLowerCase('ko');
  let base = [...sessions.values()].sort((a, b) => (a.updatedAt < b.updatedAt ? 1 : -1));
  const hostsQ = q.get('host') ? new Set(q.get('host').split(',')) : null;
  if (hostsQ) base = base.filter((s) => hostsQ.has(s.host));
  if (q.get('repo')) base = base.filter((s) => s.repoPath === q.get('repo') || s.repoName === q.get('repo'));
  if (needle) base = base.filter((s) => `${s.title}\n${s.lastLine}\n${s.repoName}\n${s.repoPath}`.toLocaleLowerCase('ko').includes(needle));
  // source= accepts the real server's aliases and several values (claude,codex)
  const alias = { 'claude-code': 'claude-code', claude: 'claude-code', codex: 'codex', antigravity: 'antigravity', agy: 'antigravity', gemini: 'antigravity', studio: 'studio' };
  const sources = new Set(String(q.get('source') ?? '').split(',').map((w) => alias[w.trim().toLowerCase()]).filter(Boolean));
  const all = sources.size ? base.filter((s) => sources.has(s.source)) : base;
  // v1 apps (no X-App-Platform, no limit) get every session like before
  const limit = !v2 && !q.get('limit') && !q.get('cursor') ? Math.max(1, all.length) : Math.min(200, Math.max(1, Number(q.get('limit') ?? 50) || 50));
  const offset = /^\d+$/.test(q.get('cursor') ?? '') ? Number(q.get('cursor')) : 0;
  const page = all.slice(offset, offset + limit).map(summaryOf);
  const counts = { 'claude-code': 0, codex: 0, antigravity: 0, studio: 0 };
  for (const x of base) counts[x.source] += 1;
  return { counts, hosts: hosts.map((h) => ({ ...h, lastSeenAt: iso(new Date()) })), models, repos, sessions: page, ...(offset + limit < all.length ? { nextCursor: String(offset + limit) } : {}), total: all.length };
}

function detailView(s, q) {
  const before = /^\d+$/.test(q.get('before') ?? '') ? Number(q.get('before')) : s.turns.length;
  const limit = Math.min(400, Math.max(1, Number(q.get('limit') ?? 80) || 80));
  const end = Math.min(before, s.turns.length);
  const start = Math.max(0, end - limit);
  if (!q.get('before')) s.unreadMessages = 0;
  return {
    session: {
      ...summaryOf(s), unreadMessages: 0, turns: s.turns.slice(start, end), firstIndex: start, hasMore: start > 0,
      gitStatus: ' M src/payments/retry.ts\n?? tests/payments.test.ts\n?? notes.md', gitDiffStat: diffFor().stat, gitDiff: PATCH.slice(0, 24_000),
      ...(subagentsOf.has(s.id) ? { subagents: subagentsOf.get(s.id).map(({ turns: _t, ...x }) => x) } : {}),
    },
    models,
    suggestedReviewer: vendorOf(s.model) === 'claude' ? 'agy:gemini-4-neon-high' : 'claude:opus',
  };
}

// ---------- actions ----------
const err = (status, error, message) => ({ status, body: { ok: false, error, ...(message ? { message } : {}) } });
const okData = (action, data) => ({ status: 200, body: { ok: true, view: 'devstudio', action, data: { ok: true, ...data } } });

function mentions(prompt, participants) {
  const out = [];
  const text = prompt.replace(/(^|\s)@([A-Za-z][A-Za-z0-9:._-]{1,80})/g, (w, lead, word) => {
    const v = word.toLowerCase();
    const vendor = v === 'gemini' || v === 'antigravity' ? 'agy' : v;
    if (['claude', 'codex', 'agy'].includes(vendor)) {
      const id = participants.find((p) => vendorOf(p) === vendor) ?? models.find((m) => m.vendor === vendor).id;
      if (!out.includes(id)) out.push(id);
      return lead;
    }
    if (models.some((m) => m.id === word)) { if (!out.includes(word)) out.push(word); return lead; }
    return w;
  });
  return { targets: out, prompt: text.trim() };
}

function act(action, b) {
  const s = typeof b.sessionId === 'string' ? sessions.get(b.sessionId) : undefined;
  const needS = () => (s ? null : err(404, 'not_found', '세션을 찾지 못했어요.'));
  const offline = (host) => hosts.find((h) => h.id === host)?.online === false;

  if (action === 'create' || action === 'fork') {
    const parent = action === 'fork' ? sessions.get(b.parentId) : undefined;
    if (action === 'fork' && !parent) return err(404, 'not_found', '부모 세션을 찾지 못했어요.');
    const prompt = String(b.prompt ?? '').trim();
    if (!prompt) return err(400, 'prompt_required', '할 일을 적어 주세요.');
    const host = parent?.host ?? (typeof b.host === 'string' && b.host ? b.host : 'server');
    if (offline(host)) return err(503, 'host_offline', '개발 맥이 꺼져 있거나 연결되지 않아요.');
    const repo = parent ? { name: parent.repoName, path: parent.repoPath } : repoList.find((r) => r.path === b.repoPath && r.host === host) ?? repoList.find((r) => r.path === b.repoPath);
    if (!repo) return err(400, 'invalid_repo', '허용된 프로젝트 경로를 골라 주세요.');
    const ms = Array.isArray(b.models) && b.models.length ? b.models : [b.model ?? parent?.model ?? 'claude:opus'];
    const title = String(b.title ?? prompt).replace(/\s+/g, ' ').slice(0, 72);
    const slug = `${(title.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || 'task')}-${randomBytes(2).toString('hex')}`;
    const wt = action === 'fork' ? b.worktree !== false : b.worktree === true;
    const local = `studio:${randomBytes(6).toString('hex')}`;
    const id = host === 'server' ? local : `${host}/${local}`;
    const rootPath = (parent?.repoPath ?? repo.path).replace(/\/\.ax-worktrees\/.*$/, '');
    const images = Array.isArray(b.images) ? b.images.filter((x) => attachments.has(x)).map((x) => ({ id: x, url: `dev/attach/${x}`, name: attachments.get(x).name })) : [];
    addSession({
      id, host, source: 'studio', title, repoName: repo.name, repoPath: wt ? `${rootPath}/.ax-worktrees/${slug}` : repo.path,
      branch: wt ? (b.branch || `ax/${slug}`) : 'main', model: ms[0], participants: [...new Set(ms)], ...(parent ? { parentId: parent.id } : {}), ...(wt ? { worktree: true } : {}),
      turns: [{ id: tid('u'), role: 'user', text: prompt, at: iso(new Date()), status: 'done', ...(images.length ? { images } : {}) }],
    });
    const ns = sessions.get(id);
    simulateRun(ns, ms[0], {
      onDone: parent ? (turn) => {
        const m = { id: tid('m'), role: 'message', text: `하위 세션 "${ns.title}" 작업이 끝났어요 (브랜치 ${ns.branch}): ${turn.text.slice(0, 200)}`, at: iso(new Date()), status: 'done', from: { sessionId: ns.id, title: ns.title, host: ns.host } };
        parent.turns.push(m);
        parent.unreadMessages = (parent.unreadMessages ?? 0) + 1;
        emit(parent.id, 'turn', { sessionId: parent.id, turn: m });
        touch(parent);
      } : undefined,
    });
    return okData(action, { sessionId: id, session: detailView(ns, new URLSearchParams()).session });
  }

  if (action === 'send' || action === 'applyReview') {
    const e = needS(); if (e) return e;
    if (offline(s.host)) return err(503, 'host_offline', '개발 맥이 꺼져 있거나 연결되지 않아요.');
    if (s.status !== 'idle') return err(409, 'busy', '이 세션은 이미 실행 중이에요. 끝난 뒤 다시 시도하거나 중지해 주세요.');
    let prompt = String(b.prompt ?? '').trim();
    if (action === 'applyReview') {
      const rev = s.turns.find((t) => t.id === b.reviewTurnId && t.role === 'review');
      if (!rev) return err(404, 'not_found', '검토 결과를 찾지 못했어요.');
      prompt = `${modelById(rev.model).label} 교차 검토 결과를 반영해서 코드를 수정하고 검증해 주세요.\n\n검토 요약: ${rev.review?.summary ?? rev.text}`;
    }
    if (!prompt) return err(400, 'invalid_input', '세션과 지시 내용을 확인해 주세요.');
    if (action === 'send' && b.collab) {
      const bad = startCollab(s, b);
      if (bad) return bad;
      return okData(action, { session: detailView(s, new URLSearchParams()).session });
    }
    const mm = mentions(prompt, s.participants);
    let targets = [...(Array.isArray(b.targets) ? b.targets : []), ...mm.targets].filter((t) => models.some((m) => m.id === t));
    if (!targets.length) targets = [b.executorModel ?? b.model ?? s.model];
    targets = [...new Set(targets)].slice(0, 4);
    s.participants = [...new Set([...s.participants, ...targets])];
    const images = Array.isArray(b.images) ? b.images.filter((x) => attachments.has(x)).map((x) => ({ id: x, url: `dev/attach/${x}`, name: attachments.get(x).name })) : [];
    const u = { id: tid('u'), role: 'user', text: mm.prompt || prompt, at: iso(new Date()), status: 'done', ...(images.length ? { images } : {}) };
    s.turns.push(u);
    emit(s.id, 'turn', { sessionId: s.id, turn: u });
    runTargets(s, targets, b.mode === 'relay' ? 'relay' : 'each');
    return okData(action, { session: detailView(s, new URLSearchParams()).session });
  }

  if (action === 'invite' || action === 'uninvite') {
    const e = needS(); if (e) return e;
    const m = String(b.model ?? '');
    if (!models.some((x) => x.id === m)) return err(400, 'invalid_input', '세션과 모델을 골라 주세요.');
    s.participants = action === 'invite' ? [...new Set([...s.participants, m])] : s.participants.filter((p) => p !== m);
    if (!s.participants.length) s.participants = [s.model];
    touch(s);
    return okData(action, { participants: s.participants });
  }

  if (action === 'message') {
    const to = sessions.get(b.toSessionId);
    if (!to) return err(404, 'not_found', '받는 세션을 찾지 못했어요.');
    if (offline(to.host)) return err(503, 'host_offline', '개발 맥이 꺼져 있거나 연결되지 않아요.');
    const text = String(b.text ?? '').trim();
    if (!text) return err(400, 'invalid_input', '메시지를 적어 주세요.');
    const from = sessions.get(b.fromSessionId);
    const turn = { id: tid('m'), role: 'message', text, at: iso(new Date()), status: 'done', from: from ? { sessionId: from.id, title: from.title, host: from.host } : { sessionId: '', title: '사용자', host: 'server' } };
    to.turns.push(turn);
    to.unreadMessages = (to.unreadMessages ?? 0) + 1;
    emit(to.id, 'turn', { sessionId: to.id, turn });
    touch(to);
    let running = false;
    if (b.run === true && to.status === 'idle') {
      running = true;
      simulateRun(to, to.model, {
        text: `"${from?.title ?? '다른 세션'}"에서 온 질문에 답할게요. API 스키마는 { sessions, nextCursor, total } 이고 cursor는 숫자 문자열이에요.`,
        onDone: (answer) => {
          if (!from) return;
          const back = { id: tid('m'), role: 'message', text: answer.text, at: iso(new Date()), status: 'done', from: { sessionId: to.id, title: to.title, host: to.host } };
          from.turns.push(back);
          from.unreadMessages = (from.unreadMessages ?? 0) + 1;
          emit(from.id, 'turn', { sessionId: from.id, turn: back });
          touch(from);
        },
      });
    }
    return okData(action, { turn, running });
  }

  if (action === 'stop') {
    const e = needS(); if (e) return e;
    let stopped = s.status !== 'idle';
    if (stopped) s.stopRequested = true;
    if (s._collab && s.collab?.status === 'running') { s._collab.stop = true; stopped = true; }
    if (s._collab && s.collab?.status === 'needs_owner' && !s._collab.decided) {
      // waiting for the owner's card: the card stops working, the PR stays open
      s._collab.decided = 'cancelled';
      for (const x of s.collab.steps) if (x.status === 'running') Object.assign(x, { status: 'skipped', detail: '중지 — PR은 열어 뒀어요.' });
      Object.assign(s.collab, { status: 'stopped', detail: '중지했어요. PR은 열어 뒀어요.' });
      emitCollab(s);
      stopped = true;
    }
    return okData(action, { stopped });
  }

  if (action === 'delete') {
    const e = needS(); if (e) return e;
    if (s.source !== 'studio') return okData(action, { deleted: false });
    sessions.delete(s.id);
    return okData(action, { deleted: true });
  }

  if (action === 'rename') {
    const e = needS(); if (e) return e;
    const title = String(b.title ?? '').replace(/\s+/g, ' ').trim().slice(0, 80);
    if (!title) return err(400, 'invalid_input', '세션 이름과 ID를 확인해 주세요.');
    s.title = title;
    touch(s);
    return okData(action, { title });
  }

  if (action === 'review') {
    const e = needS(); if (e) return e;
    if (s.status !== 'idle') return err(409, 'busy', '이 세션은 이미 실행 중이에요. 끝난 뒤 검토를 요청해 주세요.');
    const reviewer = String(b.reviewerModel ?? b.model ?? 'agy:gemini-4-neon-high');
    const turn = { id: tid('r'), role: 'review', model: reviewer, vendor: vendorOf(reviewer), text: `${modelById(reviewer).label} 교차 검토 중…`, at: iso(new Date()), status: 'running' };
    s.turns.push(turn);
    setStatus(s, 'reviewing');
    emit(s.id, 'turn', { sessionId: s.id, turn });
    setTimeout(() => {
      const review = { verdict: 'changes_requested', summary: '재시도 간격은 좋아졌지만 멱등성 키가 빠졌어요.', issues: [
        { severity: 'high', file: 'src/payments/retry.ts', detail: '같은 결제를 두 번 청구할 수 있어요. Idempotency-Key 헤더를 넣어 주세요.' },
        { severity: 'low', file: 'tests/payments.test.ts', detail: '지터 범위 테스트가 없어요.' },
      ], targetTurnId: [...s.turns].reverse().find((t) => t.role === 'assistant')?.id };
      Object.assign(turn, { status: 'done', text: review.summary, review, at: iso(new Date()) });
      emit(s.id, 'turn', { sessionId: s.id, turn });
      setStatus(s, 'idle');
    }, 2500);
    return okData(action, { session: detailView(s, new URLSearchParams()).session });
  }

  return err(404, 'unknown_action', '지원하지 않는 동작이에요.');
}

// ---------- http ----------
export const devViews = [
  { name: 'devstudio', version: 2, actions: ['create', 'send', 'invite', 'uninvite', 'message', 'fork', 'stop', 'delete', 'rename', 'review', 'applyReview'] },
  { name: 'devprs', version: 1, actions: [] },
  { name: 'devices', version: 1, actions: [] },
];

function sse(req, res, attach) {
  res.writeHead(200, { 'Content-Type': 'text/event-stream; charset=utf-8', 'Cache-Control': 'no-store', Connection: 'keep-alive' });
  res.write(': open\n\n');
  const write = (event, id, data) => res.write(`event: ${event}\n${id ? `id: ${id}\n` : ''}data: ${JSON.stringify(data)}\n\n`);
  const off = attach(write);
  const keep = setInterval(() => res.write(': keepalive\n\n'), 20_000);
  req.on('close', () => { clearInterval(keep); off(); });
}

/**
 * Handles devstudio v2 under /m/v1/app/ (after auth). Returns true when it answered.
 * helpers: { send(res, status, body), readBody(req), readJson(req), devices(deviceToken) }
 */
export async function handleDev(req, res, path, url, h) {
  const m = req.method;
  const q = url.searchParams;

  if (m === 'GET' && path === 'views/devstudio') {
    if (q.get('diff')) {
      if (!sessions.has(q.get('diff'))) { h.send(res, 404, { ok: false, error: 'not_found', message: '세션을 찾지 못했어요.' }); return true; }
      h.send(res, 200, { ok: true, view: 'devstudio', version: 2, data: diffFor() });
      return true;
    }
    if (q.get('session') && q.get('subagent')) {
      const parent = sessions.get(q.get('session'));
      const sub = subagentsOf.get(q.get('session'))?.find((x) => x.id === q.get('subagent'));
      if (!parent || !sub) { h.send(res, 404, { ok: false, error: 'not_found', message: '하위 에이전트를 찾지 못했어요.' }); return true; }
      const { turns, ...rest } = sub;
      h.send(res, 200, { ok: true, view: 'devstudio', version: 2, data: { session: {
        ...summaryOf(parent), ...rest, parentId: parent.id, participants: [sub.model], model: sub.model, deletable: false, unreadMessages: 0,
        turns, firstIndex: 0, hasMore: false, gitStatus: '', gitDiffStat: '', gitDiff: '',
      }, models } });
      return true;
    }
    if (q.get('session')) {
      const s = sessions.get(q.get('session'));
      if (!s) { h.send(res, 404, { ok: false, error: 'not_found', message: '세션을 찾지 못했어요.' }); return true; }
      h.send(res, 200, { ok: true, view: 'devstudio', version: 2, data: detailView(s, q) });
      return true;
    }
    h.send(res, 200, { ok: true, view: 'devstudio', version: 2, data: listView(q, typeof req.headers['x-app-platform'] === 'string') });
    return true;
  }

  const actMatch = /^views\/devstudio\/([A-Za-z]+)$/.exec(path);
  if (m === 'POST' && actMatch) {
    const body = (await h.readJson(req)) ?? {};
    const r = act(actMatch[1], body);
    h.send(res, r.status, r.body);
    return true;
  }

  if (m === 'GET' && path === 'views/devprs') {
    const s = q.get('session') ? sessions.get(q.get('session')) : undefined;
    if (q.get('session') && !s) { h.send(res, 404, { ok: false, error: 'not_found' }); return true; }
    const branch = s?.branch;
    const prs = branch && branch !== 'main' ? PRS.filter((p) => p.headRefName === branch) : PRS;
    h.send(res, 200, { ok: true, view: 'devprs', version: 1, data: { prs: prs.length ? prs : PRS } });
    return true;
  }

  if (m === 'GET' && path === 'dev/stream') {
    const id = q.get('session');
    if (id) {
      const s = sessions.get(id);
      const last = Number(req.headers['last-event-id'] ?? 0) || 0;
      sse(req, res, (write) => {
        if (last > 0) for (const e of rings.get(id) ?? []) { if (e.seq > last) write(e.type, e.seq, e.data); }
        else if (s) {
          write('status', 0, { sessionId: id, status: s.status });
          if (s.live) write('turn', 0, { sessionId: id, turn: s.live });
        }
        const set = subs.get(id) ?? new Set();
        set.add(write);
        subs.set(id, set);
        return () => set.delete(write);
      });
      return true;
    }
    sse(req, res, (write) => { summarySubs.add(write); return () => summarySubs.delete(write); });
    return true;
  }

  if (m === 'POST' && path === 'dev/attach') {
    const bytes = await h.readBody(req);
    if (bytes.length > 12 * 1024 * 1024) { h.send(res, 413, { ok: false, error: 'too_large' }); return true; }
    const contentType = String(req.headers['content-type'] ?? '').split(';')[0].trim().toLowerCase();
    if (!/^(image\/(png|jpeg|gif|webp|heic)|application\/(pdf|json)|text\/[\w.+-]+)$/.test(contentType)) { h.send(res, 415, { ok: false, error: 'unsupported_type' }); return true; }
    let name = String(req.headers['x-file-name'] ?? 'file');
    try { name = decodeURIComponent(name); } catch { /* raw */ }
    const id = randomBytes(12).toString('base64url');
    attachments.set(id, { contentType, name, bytes });
    if (attachments.size > 200) attachments.delete(attachments.keys().next().value);
    h.send(res, 200, { ok: true, id, url: `dev/attach/${id}`, name });
    return true;
  }
  const att = /^dev\/attach\/(?:[a-z0-9-]+\/)?([A-Za-z0-9_-]{16,40})$/.exec(path);
  if (m === 'GET' && att) {
    const f = attachments.get(att[1]);
    if (!f) { h.send(res, 404, { ok: false }); return true; }
    res.writeHead(200, { 'Content-Type': f.contentType, 'Content-Length': f.bytes.length, 'Cache-Control': 'private, max-age=3600' });
    res.end(f.bytes);
    return true;
  }

  if (m === 'GET' && path === 'dev/preview') {
    h.send(res, 200, { ok: true, simulators, web });
    return true;
  }
  const shot = /^dev\/preview\/sim\/([a-z0-9-]+)\/([0-9A-Fa-f-]{36})\.jpg$/.exec(path);
  if (m === 'GET' && shot) {
    if (shot[2] !== SIM_UDID || shot[1] !== 'devmac') { h.send(res, 404, { ok: false }); return true; }
    const frame = SIM_FRAMES[Math.floor(Date.now() / 1000) % SIM_FRAMES.length];
    res.writeHead(200, { 'Content-Type': 'image/jpeg', 'Content-Length': frame.length, 'Cache-Control': 'no-store' });
    res.end(frame);
    return true;
  }
  const open = /^dev\/preview\/sim\/([a-z0-9-]+)\/([0-9A-Fa-f-]{36})\/open$/.exec(path);
  if (m === 'POST' && open) {
    const body = (await h.readJson(req)) ?? {};
    if (typeof body.url !== 'string' || !/^[A-Za-z][A-Za-z0-9+.-]{0,30}:\S+$/.test(body.url)) { h.send(res, 400, { ok: false, error: 'shape' }); return true; }
    if (open[2] !== SIM_UDID) { h.send(res, 404, { ok: false }); return true; }
    h.send(res, 200, { ok: true });
    return true;
  }

  const wm = /^dev\/web\/([a-z0-9-]+)\/(\d{4,5})(\/.*)?$/.exec(path);
  if (wm) {
    const host = wm[1];
    const port = Number(wm[2]);
    if (!web.some((w) => w.host === host && w.port === port)) { h.send(res, 502, { ok: false, error: 'unreachable' }); return true; }
    const page = webPage(host, port, wm[3] ?? '/');
    const headers = { 'Content-Type': page.type, 'Content-Length': Buffer.byteLength(page.body) };
    if (req.headers.authorization) {
      const id = randomBytes(24).toString('base64url');
      const prefix = `/m/v1/app/dev/web/${host}/${port}/`;
      webSessions.set(id, { prefix, expiresAt: Date.now() + 3600_000 });
      headers['Set-Cookie'] = `ax_web=${id}; Path=${prefix}; HttpOnly; SameSite=Lax; Max-Age=3600`;
    }
    res.writeHead(200, headers);
    res.end(m === 'HEAD' ? undefined : page.body);
    return true;
  }

  return false;
}

/** Dev helper: flip devmac online/offline (offline → its sessions idle, actions 503). */
export function setDevmacOnline(on) {
  hosts.find((h) => h.id === 'devmac').online = on;
  if (!on) for (const s of sessions.values()) if (s.host === 'devmac' && s.status !== 'idle') s.status = 'idle';
}
