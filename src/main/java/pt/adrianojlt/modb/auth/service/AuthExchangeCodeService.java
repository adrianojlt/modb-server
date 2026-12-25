package pt.adrianojlt.modb.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pt.adrianojlt.modb.auth.dto.ExchangeCodeIssueResponse;
import pt.adrianojlt.modb.auth.entity.AuthExchangeCode;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.auth.security.OpaqueTokenService;
import pt.adrianojlt.modb.common.exception.InvalidExchangeCodeException;
import pt.adrianojlt.modb.common.exception.UserNotFoundException;

@Service
public class AuthExchangeCodeService {

    public static final Duration EXCHANGE_CODE_TTL = Duration.ofMinutes(2);

    private static final Logger log = LoggerFactory.getLogger(AuthExchangeCodeService.class);

    private final Clock clock;
    private final UserRepository userRepository;
    private final OpaqueTokenService opaqueTokenService;
    private final AuthExchangeCodeRepository exchangeCodeRepository;

    public AuthExchangeCodeService(
            Clock clock,
            UserRepository userRepository,
            OpaqueTokenService opaqueTokenService,
            AuthExchangeCodeRepository exchangeCodeRepository) {
        this.clock = clock;
        this.userRepository = userRepository;
        this.opaqueTokenService = opaqueTokenService;
        this.exchangeCodeRepository = exchangeCodeRepository;
    }

    @Transactional
    public String issueCodeForUser(User user) {
        Instant now = clock.instant();
        String rawCode = opaqueTokenService.generateOpaqueToken();
        String codeHash = opaqueTokenService.sha256Hex(rawCode);
        AuthExchangeCode exchangeCode = new AuthExchangeCode(
                codeHash,
                user,
                now,
                now.plus(EXCHANGE_CODE_TTL));
        exchangeCodeRepository.save(exchangeCode);

        return rawCode;
    }

    @Transactional
    public ExchangeCodeIssueResponse issueCodeForUserId(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(UserNotFoundException::new);
        String rawCode = issueCodeForUser(user);

        return new ExchangeCodeIssueResponse(rawCode, EXCHANGE_CODE_TTL.toSeconds());
    }

    @Transactional
    public User consumeCode(String rawCode) {
        Instant now = clock.instant();
        String codeHash = opaqueTokenService.sha256Hex(rawCode.trim());
        AuthExchangeCode exchangeCode = exchangeCodeRepository.findByCodeHash(codeHash)
                .orElseThrow(() -> {
                    log.warn("exchange_code_not_found");
                    return new InvalidExchangeCodeException();
                });

        if (exchangeCode.isConsumed() || exchangeCode.isExpired(now)) {
            log.warn("exchange_code_inactive code_id={}", exchangeCode.getId());
            throw new InvalidExchangeCodeException();
        }

        exchangeCode.consume(now);
        exchangeCodeRepository.save(exchangeCode);

        return exchangeCode.getUser();
    }
}
