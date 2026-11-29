package com.QuoocsCuongwf.EFEWallet.WalletService.controller;

import com.QuoocsCuongwf.EFEWallet.WalletService.Enum.WalletStatus;
import com.QuoocsCuongwf.EFEWallet.WalletService.Repository.TransactionRepository;
import com.QuoocsCuongwf.EFEWallet.WalletService.Repository.WalletAuditLogRepository;
import com.QuoocsCuongwf.EFEWallet.WalletService.Repository.WalletRepository;
import com.QuoocsCuongwf.EFEWallet.WalletService.annotation.Idempotent;
import com.QuoocsCuongwf.EFEWallet.WalletService.entity.TransactionEntity;
import com.QuoocsCuongwf.EFEWallet.WalletService.entity.WalletAuditLog;
import com.QuoocsCuongwf.EFEWallet.WalletService.entity.WalletEntity;
import com.QuoocsCuongwf.EFEWallet.WalletService.enums.TransactionStatus;
import com.QuoocsCuongwf.EFEWallet.WalletService.enums.TransactionType;
import com.QuoocsCuongwf.EFEWallet.WalletService.util.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/wallet")
@RequiredArgsConstructor
public class AdminWalletController {
    private static final UUID SYSTEM_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000000");
    private static final String SYSTEM_WALLET = "SYSTEM";

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final WalletAuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_WALLETS')")
    @Transactional(readOnly = true)
    public WalletStats stats() {
        return new WalletStats(walletRepository.count(),
                walletRepository.countByWalletStatus(WalletStatus.ACTIVATE),
                walletRepository.countByWalletStatus(WalletStatus.LOCKED),
                walletRepository.sumBalances(),
                transactionRepository.count(),
                transactionRepository.countByStatus(TransactionStatus.SUCCESS),
                transactionRepository.countByStatus(TransactionStatus.FAILED));
    }

    @GetMapping("/stats/transaction-analytics")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_WALLETS')")
    @Transactional(readOnly = true)
    public TransactionAnalytics transactionAnalytics() {
        LocalDateTime now = LocalDateTime.now();
        return new TransactionAnalytics(
                aggregateTransactionsSince(now.minusDays(1)),
                aggregateTransactionsSince(now.minusDays(7)),
                aggregateTransactionsSince(now.minusDays(30)));
    }

    @GetMapping("/stats/top-wallets")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_WALLETS')")
    @Transactional(readOnly = true)
    public PageResult<WalletView> topWallets() {
        return PageResult.from(walletRepository.findAllByOrderByBalanceDesc(
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "balance")))
                .map(AdminWalletController::toWalletView));
    }

    @GetMapping("/wallets")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_WALLETS')")
    @Transactional(readOnly = true)
    public PageResult<WalletView> wallets(
            @RequestParam(required = false) String walletAddress,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) WalletStatus status,
            @RequestParam(required = false) BigDecimal minBalance,
            @RequestParam(required = false) BigDecimal maxBalance,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        validateBalanceRange(minBalance, maxBalance);
        Specification<WalletEntity> specification = (root, query, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (walletAddress != null && !walletAddress.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("walletAddress")),
                        "%" + walletAddress.trim().toLowerCase() + "%"));
            }
            if (userId != null) predicates.add(cb.equal(root.get("userId"), userId));
            if (status != null) predicates.add(cb.equal(root.get("walletStatus"), status));
            if (minBalance != null) predicates.add(cb.greaterThanOrEqualTo(root.get("balance"), minBalance));
            if (maxBalance != null) predicates.add(cb.lessThanOrEqualTo(root.get("balance"), maxBalance));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return PageResult.from(walletRepository.findAll(specification, pageRequest(page, size))
                .map(AdminWalletController::toWalletView));
    }

    @GetMapping("/wallets/{walletId}")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_WALLETS')")
    @Transactional(readOnly = true)
    public WalletDetail wallet(@PathVariable UUID walletId) {
        WalletEntity wallet = findWallet(walletId);
        List<TransactionView> recentTransactions = transactionRepository.findAll(
                transactionForWallet(wallet), PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(AdminWalletController::toTransactionView).getContent();
        return new WalletDetail(toWalletView(wallet), recentTransactions);
    }

    @GetMapping("/wallets/by-user/{userId}")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_WALLETS')")
    @Transactional(readOnly = true)
    public WalletView walletByUser(@PathVariable UUID userId) {
        return walletRepository.findByUserId(userId).map(AdminWalletController::toWalletView)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found"));
    }

    @PatchMapping("/wallets/{walletId}/status")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_WALLETS')")
    @Transactional
    public WalletView setWalletStatus(@PathVariable UUID walletId, @Valid @RequestBody WalletStatusRequest request,
                                      HttpServletRequest httpRequest) {
        WalletEntity wallet = walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found"));
        WalletView before = toWalletView(wallet);
        if (request.status() == WalletStatus.LOCKED) {
            wallet.setWalletStatus(WalletStatus.LOCKED);
            wallet.setLockedReason(request.reason());
            wallet.setLockedBy(SecurityUtils.getCurrentUserId());
            wallet.setLockedAt(LocalDateTime.now());
        } else {
            wallet.setWalletStatus(WalletStatus.ACTIVATE);
            wallet.setLockedReason(null);
            wallet.setLockedBy(null);
            wallet.setLockedAt(null);
        }
        wallet.setUpdatedAt(LocalDateTime.now());
        wallet = walletRepository.save(wallet);
        WalletView after = toWalletView(wallet);
        recordAudit("WALLET_STATUS", "WALLET", walletId.toString(), request.reason(),
                before, after, httpRequest);
        return after;
    }

    @PostMapping("/wallets/{walletId}/deposit")
    @Idempotent(type = TransactionType.DEPOSIT)
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('DEPOSIT')")
    @Transactional
    public TransactionView deposit(@PathVariable UUID walletId, @Valid @RequestBody MoneyRequest request,
                                   @RequestHeader("Idempotency-Key") String idempotencyKey,
                                   HttpServletRequest httpRequest) {
        WalletEntity wallet = activeWalletForUpdate(walletId);
        BigDecimal before = wallet.getBalance();
        wallet.setBalance(before.add(request.amount()));
        wallet.setUpdatedAt(LocalDateTime.now());
        walletRepository.save(wallet);
        TransactionEntity transaction = saveMoneyTransaction(idempotencyKey, request,
                TransactionType.DEPOSIT, SYSTEM_USER_ID, SYSTEM_WALLET, wallet.getUserId(), wallet.getWalletAddress(),
                request.amount(), request.externalTransactionId());
        recordAudit("WALLET_DEPOSIT", "WALLET", walletId.toString(), request.description(),
                Map.of("balance", before), Map.of("balance", wallet.getBalance(), "transactionId", transaction.getId()),
                httpRequest);
        return toTransactionView(transaction);
    }

    @PostMapping("/wallets/{walletId}/withdraw")
    @Idempotent(type = TransactionType.WITHDRAW)
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('WITHDRAW')")
    @Transactional
    public TransactionView withdraw(@PathVariable UUID walletId, @Valid @RequestBody MoneyRequest request,
                                    @RequestHeader("Idempotency-Key") String idempotencyKey,
                                    HttpServletRequest httpRequest) {
        WalletEntity wallet = activeWalletForUpdate(walletId);
        BigDecimal before = wallet.getBalance();
        requireSufficientBalance(before, request.amount());
        wallet.setBalance(before.subtract(request.amount()));
        wallet.setUpdatedAt(LocalDateTime.now());
        walletRepository.save(wallet);
        TransactionEntity transaction = saveMoneyTransaction(idempotencyKey, request,
                TransactionType.WITHDRAW, wallet.getUserId(), wallet.getWalletAddress(), SYSTEM_USER_ID,
                SYSTEM_WALLET, request.amount(), request.externalTransactionId());
        recordAudit("WALLET_WITHDRAW", "WALLET", walletId.toString(), request.description(),
                Map.of("balance", before), Map.of("balance", wallet.getBalance(), "transactionId", transaction.getId()),
                httpRequest);
        return toTransactionView(transaction);
    }

    @PostMapping("/wallets/{walletId}/adjust")
    @Idempotent(type = TransactionType.ADJUSTMENT)
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMIN_VIEW_ALL_WALLETS')")
    @Transactional
    public TransactionView adjust(@PathVariable UUID walletId, @Valid @RequestBody AdjustmentRequest request,
                                  @RequestHeader("Idempotency-Key") String idempotencyKey,
                                  HttpServletRequest httpRequest) {
        WalletEntity wallet = activeWalletForUpdate(walletId);
        BigDecimal before = wallet.getBalance();
        boolean credit = request.direction() == AdjustmentDirection.CREDIT;
        if (!credit) requireSufficientBalance(before, request.amount());
        wallet.setBalance(credit ? before.add(request.amount()) : before.subtract(request.amount()));
        wallet.setUpdatedAt(LocalDateTime.now());
        walletRepository.save(wallet);
        TransactionEntity transaction = saveMoneyTransaction(idempotencyKey, request,
                TransactionType.ADJUSTMENT, credit ? SYSTEM_USER_ID : wallet.getUserId(),
                credit ? SYSTEM_WALLET : wallet.getWalletAddress(),
                credit ? wallet.getUserId() : SYSTEM_USER_ID,
                credit ? wallet.getWalletAddress() : SYSTEM_WALLET, request.amount(), null);
        recordAudit("WALLET_ADJUSTMENT", "WALLET", walletId.toString(), request.description(),
                Map.of("balance", before), Map.of("balance", wallet.getBalance(), "transactionId", transaction.getId()),
                httpRequest);
        return toTransactionView(transaction);
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_TRANSACTIONS')")
    @Transactional(readOnly = true)
    public PageResult<TransactionView> transactions(
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String walletAddress,
            @RequestParam(required = false) LocalDateTime fromDate,
            @RequestParam(required = false) LocalDateTime toDate,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        validateBalanceRange(minAmount, maxAmount);
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fromDate must not be after toDate");
        }
        Specification<TransactionEntity> specification = (root, query, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (type != null) predicates.add(cb.equal(root.get("type"), type));
            if (userId != null) predicates.add(cb.or(cb.equal(root.get("fromUserId"), userId),
                    cb.equal(root.get("toUserId"), userId)));
            if (walletAddress != null && !walletAddress.isBlank()) {
                String address = walletAddress.trim().toLowerCase();
                predicates.add(cb.or(cb.like(cb.lower(root.get("fromWallet")), "%" + address + "%"),
                        cb.like(cb.lower(root.get("toWallet")), "%" + address + "%")));
            }
            if (fromDate != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
            if (toDate != null) predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate));
            if (minAmount != null) predicates.add(cb.greaterThanOrEqualTo(root.get("amount"), minAmount));
            if (maxAmount != null) predicates.add(cb.lessThanOrEqualTo(root.get("amount"), maxAmount));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return PageResult.from(transactionRepository.findAll(specification, pageRequest(page, size))
                .map(AdminWalletController::toTransactionView));
    }

    @GetMapping("/transactions/{id}")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_TRANSACTIONS')")
    @Transactional(readOnly = true)
    public TransactionView transaction(@PathVariable UUID id) {
        return transactionRepository.findById(id).map(AdminWalletController::toTransactionView)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));
    }

    @PostMapping("/transactions/{id}/reverse")
    @Idempotent(type = TransactionType.REFUND)
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMIN_VIEW_ALL_TRANSACTIONS')")
    @Transactional
    public TransactionView reverse(@PathVariable UUID id, @Valid @RequestBody ReverseRequest request,
                                   @RequestHeader("Idempotency-Key") String idempotencyKey,
                                   HttpServletRequest httpRequest) {
        TransactionEntity original = transactionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));
        if (original.getType() != TransactionType.TRANSFER || original.getStatus() != TransactionStatus.SUCCESS
                || original.getRelatedTransactionId() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only successful transfers that have not been reversed can be reversed");
        }
        WalletEntity senderSnapshot = walletRepository.findByWalletAddress(original.getFromWallet())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Sender wallet not found"));
        WalletEntity recipientSnapshot = walletRepository.findByWalletAddress(original.getToWallet())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Recipient wallet not found"));
        List<WalletEntity> wallets = walletRepository.findAllByIdInForUpdate(
                List.of(senderSnapshot.getId(), recipientSnapshot.getId()));
        WalletEntity sender = wallets.stream().filter(wallet -> wallet.getId().equals(senderSnapshot.getId()))
                .findFirst().orElseThrow();
        WalletEntity recipient = wallets.stream().filter(wallet -> wallet.getId().equals(recipientSnapshot.getId()))
                .findFirst().orElseThrow();
        if (sender.getWalletStatus() != WalletStatus.ACTIVATE || recipient.getWalletStatus() != WalletStatus.ACTIVATE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Both wallets must be active to reverse a transfer");
        }
        requireSufficientBalance(recipient.getBalance(), original.getAmount());
        WalletView senderBefore = toWalletView(sender);
        WalletView recipientBefore = toWalletView(recipient);
        recipient.setBalance(recipient.getBalance().subtract(original.getAmount()));
        recipient.setUpdatedAt(LocalDateTime.now());
        sender.setBalance(sender.getBalance().add(original.getAmount()));
        sender.setUpdatedAt(LocalDateTime.now());
        walletRepository.saveAll(List.of(sender, recipient));
        original.setStatus(TransactionStatus.REVERSED);
        transactionRepository.save(original);
        TransactionEntity refund = TransactionEntity.builder()
                .fromUserId(original.getToUserId())
                .fromWallet(original.getToWallet())
                .toUserId(original.getFromUserId())
                .toWallet(original.getFromWallet())
                .idempotencyKey(idempotencyKey)
                .type(TransactionType.REFUND)
                .status(TransactionStatus.SUCCESS)
                .amount(original.getAmount())
                .fee(BigDecimal.ZERO)
                .currency(original.getCurrency() == null ? "VND" : original.getCurrency())
                .description(request.reason())
                .relatedTransactionId(original.getId())
                .build();
        refund = transactionRepository.save(refund);
        recordAudit("TX_REVERSE", "TRANSACTION", id.toString(), request.reason(),
                Map.of("status", TransactionStatus.SUCCESS, "senderWallet", senderBefore,
                        "recipientWallet", recipientBefore),
                Map.of("status", TransactionStatus.REVERSED, "refundId", refund.getId(),
                        "senderWallet", toWalletView(sender), "recipientWallet", toWalletView(recipient)),
                httpRequest);
        return toTransactionView(refund);
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('ADMIN_VIEW_ALL_TRANSACTIONS')")
    @Transactional(readOnly = true)
    public PageResult<AuditView> auditLogs(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return PageResult.from(auditLogRepository.findAll(pageRequest(page, size)).map(AuditView::from));
    }

    private WalletEntity findWallet(UUID walletId) {
        return walletRepository.findById(walletId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found"));
    }

    private WalletEntity activeWalletForUpdate(UUID walletId) {
        WalletEntity wallet = walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found"));
        if (wallet.getWalletStatus() != WalletStatus.ACTIVATE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Wallet is locked");
        }
        return wallet;
    }

    private TransactionEntity saveMoneyTransaction(String idempotencyKey, MoneyRequest request,
                                                    TransactionType type, UUID fromUserId, String fromWallet,
                                                    UUID toUserId, String toWallet, BigDecimal amount,
                                                    String externalTransactionId) {
        return saveMoneyTransaction(idempotencyKey, request.description(), type, fromUserId, fromWallet,
                toUserId, toWallet, amount, externalTransactionId);
    }

    private TransactionEntity saveMoneyTransaction(String idempotencyKey,
                                                    AdjustmentRequest request, TransactionType type,
                                                    UUID fromUserId, String fromWallet, UUID toUserId, String toWallet,
                                                    BigDecimal amount, String externalTransactionId) {
        return saveMoneyTransaction(idempotencyKey, request.description(), type, fromUserId, fromWallet,
                toUserId, toWallet, amount, externalTransactionId);
    }

    private TransactionEntity saveMoneyTransaction(String idempotencyKey, String description,
                                                    TransactionType type, UUID fromUserId, String fromWallet,
                                                    UUID toUserId, String toWallet, BigDecimal amount,
                                                    String externalTransactionId) {
        return transactionRepository.save(TransactionEntity.builder()
                .fromUserId(fromUserId)
                .fromWallet(fromWallet)
                .toUserId(toUserId)
                .toWallet(toWallet)
                .idempotencyKey(idempotencyKey)
                .type(type)
                .status(TransactionStatus.SUCCESS)
                .amount(amount)
                .fee(BigDecimal.ZERO)
                .currency("VND")
                .description(description)
                .externalTransactionId(externalTransactionId)
                .build());
    }

    private void recordAudit(String action, String targetType, String targetId, String reason,
                             Object before, Object after, HttpServletRequest request) {
        auditLogRepository.save(WalletAuditLog.builder()
                .adminUserId(SecurityUtils.getCurrentUserId())
                .action(action)
                .targetType(targetType)
                .targetId(targetId)
                .reason(reason)
                .beforeState(toJson(before))
                .afterState(toJson(after))
                .ipAddress(request.getRemoteAddr())
                .build());
    }

    private List<TransactionAggregate> aggregateTransactionsSince(LocalDateTime from) {
        return transactionRepository.summarizeByTypeAndStatusSince(from).stream()
                .map(row -> new TransactionAggregate((TransactionType) row[0], (TransactionStatus) row[1],
                        ((Number) row[2]).longValue(), (BigDecimal) row[3]))
                .toList();
    }

    private String toJson(Object value) {
        if (value == null) return null;
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to serialize audit state", exception);
        }
    }

    private static Specification<TransactionEntity> transactionForWallet(WalletEntity wallet) {
        return (root, query, cb) -> cb.or(
                cb.equal(root.get("fromWallet"), wallet.getWalletAddress()),
                cb.equal(root.get("toWallet"), wallet.getWalletAddress()));
    }

    private static WalletView toWalletView(WalletEntity wallet) {
        return new WalletView(wallet.getId(), wallet.getUserId(), wallet.getWalletAddress(), wallet.getBalance(),
                wallet.getWalletStatus(), wallet.getLockedReason(), wallet.getLockedBy(), wallet.getLockedAt(),
                wallet.getCreatedAt(), wallet.getUpdatedAt());
    }

    private static TransactionView toTransactionView(TransactionEntity transaction) {
        return new TransactionView(transaction.getId(), transaction.getFromUserId(), transaction.getFromWallet(),
                transaction.getToUserId(), transaction.getToWallet(), transaction.getIdempotencyKey(),
                transaction.getType(), transaction.getStatus(), transaction.getAmount(), transaction.getFee(),
                transaction.getCurrency(), transaction.getDescription(), transaction.getExternalTransactionId(),
                transaction.getRelatedTransactionId(), transaction.getCreatedAt(), transaction.getUpdatedAt());
    }

    private static void validateBalanceRange(BigDecimal min, BigDecimal max) {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Minimum must not exceed maximum");
        }
    }

    private static void requireSufficientBalance(BigDecimal balance, BigDecimal amount) {
        if (balance.compareTo(amount) < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient wallet balance");
        }
    }

    private static Pageable pageRequest(int page, int size) {
        if (page < 0 || size < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be non-negative and size positive");
        }
        return PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    public record WalletStats(long total, long active, long locked, BigDecimal totalBalance,
                              long totalTransactions, long successfulTransactions, long failedTransactions) {}

    public record TransactionAnalytics(List<TransactionAggregate> last24Hours,
                                      List<TransactionAggregate> last7Days,
                                      List<TransactionAggregate> last30Days) {}

    public record TransactionAggregate(TransactionType type, TransactionStatus status,
                                       long count, BigDecimal totalAmount) {}

    public record WalletView(UUID id, UUID userId, String walletAddress, BigDecimal balance, WalletStatus status,
                             String lockedReason, UUID lockedBy, LocalDateTime lockedAt,
                             LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public record WalletDetail(WalletView wallet, List<TransactionView> recentTransactions) {}

    public record TransactionView(UUID id, UUID fromUserId, String fromWallet, UUID toUserId, String toWallet,
                                  String idempotencyKey, TransactionType type, TransactionStatus status,
                                  BigDecimal amount, BigDecimal fee, String currency, String description,
                                  String externalTransactionId, UUID relatedTransactionId,
                                  LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public record AuditView(UUID id, UUID adminUserId, String action, String targetType, String targetId,
                            String reason, String beforeState, String afterState, String ipAddress,
                            LocalDateTime createdAt) {
        private static AuditView from(WalletAuditLog log) {
            return new AuditView(log.getId(), log.getAdminUserId(), log.getAction(), log.getTargetType(),
                    log.getTargetId(), log.getReason(), log.getBeforeState(), log.getAfterState(),
                    log.getIpAddress(), log.getCreatedAt());
        }
    }

    public record PageResult<T>(List<T> content, int page, int size, long totalElements,
                                int totalPages, boolean last) {
        private static <T> PageResult<T> from(Page<T> result) {
            return new PageResult<>(result.getContent(), result.getNumber(), result.getSize(),
                    result.getTotalElements(), result.getTotalPages(), result.isLast());
        }
    }

    public record WalletStatusRequest(@NotNull WalletStatus status, @NotBlank @Size(max = 500) String reason) {}

    public record MoneyRequest(@NotNull @DecimalMin("0.0001") @jakarta.validation.constraints.Digits(integer = 15, fraction = 4) BigDecimal amount,
                               @NotBlank @Size(max = 500) String description,
                               @Size(max = 150) String externalTransactionId) {}

    public enum AdjustmentDirection { CREDIT, DEBIT }

    public record AdjustmentRequest(@NotNull @DecimalMin("0.0001") @jakarta.validation.constraints.Digits(integer = 15, fraction = 4) BigDecimal amount,
                                    @NotNull AdjustmentDirection direction,
                                    @NotBlank @Size(max = 500) String description) {}

    public record ReverseRequest(@NotBlank @Size(max = 500) String reason) {}
}
