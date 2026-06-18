# Contributing

## Branch Naming

브랜치명은 이슈 번호를 포함합니다.

```text
feat/기능명#이슈번호
fix/기능명#이슈번호
refactor/기능명#이슈번호
docs/문서명#이슈번호
```

예시:

```bash
git switch -c 'feat/rating-flow#3'
```

`#`는 일부 셸에서 주석으로 해석될 수 있으므로 브랜치명은 따옴표로 감싸세요.

## Pull Request

- PR은 반드시 이슈와 연결합니다.
- 기능 변경 시 문서와 테스트를 함께 갱신합니다.
- iOS 우선 출시 기준을 깨는 변경은 별도 이슈로 합의한 뒤 진행합니다.

