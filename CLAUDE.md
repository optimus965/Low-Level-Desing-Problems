# Working agreement

This project is for learning sound engineering practices while writing code that would hold up in production.

- Produce correct, readable, maintainable, and extensible code. Apply SOLID principles where they improve the design; prefer simple solutions over speculative abstractions or unnecessary complexity.
- Consider failure modes, thread safety, shared mutable state, and race conditions whenever relevant. Add focused tests for important behavior, edge cases, and concurrency risks; run applicable checks before declaring work complete.
- Make failures diagnosable with useful, contextual logging at appropriate levels. Avoid logging secrets or sensitive data, and do not add noisy logs without diagnostic value.
- Use clear names and cohesive responsibilities. Add concise comments for non-obvious reasoning, invariants, concurrency assumptions, or surprising trade-offs so a future reader understands *why*; do not narrate self-explanatory code.
- Document nontrivial production classes and methods with concise, accurate Javadoc covering relevant business rules, parameters, results, exceptions, side effects, and concurrency behavior. Document transactions, caching, idempotency, or external interactions only when applicable. Use standard Javadoc tags and links where useful; do not document trivial accessors or invent guarantees.
- For new and updated tests, use JUnit `@DisplayName` and the shared test-only `@TestCase`/`TestType` in `com.backend.testing`. Give each test an accurate purpose, Given–When–Then conditions, and scenario type; keep the metadata aligned with its assertions rather than repeating the implementation in comments.
- Explain the design choices and nuances as we work: why an approach fits, relevant alternatives and trade-offs, risks, and what the tests establish. Help me learn rather than just handing over code.
- Review your changes critically for correctness, simplicity, security, maintainability, and unintended effects. Be honest about anything not verified.
