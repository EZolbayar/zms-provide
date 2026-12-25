package com.example.terguun.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.terguun.dto.LoanRepayment;
import com.example.terguun.dto.RecentCustomerData;
import com.example.terguun.dto.RecentCustomerData.ChangeType;
import com.example.terguun.dto.RecentUploadItem;
import com.example.terguun.dto.SainUploadPayload;
import com.example.terguun.dto.sain.CustomerAddress;
import com.example.terguun.dto.sain.CustomerBankRelation;
import com.example.terguun.dto.sain.CustomerData;
import com.example.terguun.dto.sain.CustomerUpdateData;
import com.example.terguun.dto.sain.EntityAddress;
import com.example.terguun.dto.sain.EntityData;
import com.example.terguun.dto.sain.LoanInformation;
import com.example.terguun.dto.sain.LoanPayment;
import com.example.terguun.dto.sain.LoanSchedule;
import com.example.terguun.dto.sain.LoanTransactions;
import com.example.terguun.dto.sain.LoanTransactionsUpdate;
import com.example.terguun.dto.sain.LoanUpdate;
import com.example.terguun.dto.sain.OrgCeo;
import com.example.terguun.dto.sain.OrgRate;
import com.example.terguun.exception.ResourceNotFoundException;
import com.example.terguun.model.Account;
import com.example.terguun.model.Customer;
import com.example.terguun.model.LoanInstallment;
import com.example.terguun.model.SainUploadLog;
import com.example.terguun.repository.AccountRepository;
import com.example.terguun.repository.CustomerRepository;
import com.example.terguun.repository.LoanInstallmentRepository;
import com.example.terguun.repository.LoanRepaymentRepository;
import com.example.terguun.repository.SainUploadLogRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
@RequiredArgsConstructor
public class RecentlyDataService {

        /** TBACCOUNTS.AccountStatus-ийн хаагдсан дансны утга. */
        private static final String ACCOUNT_STATUS_CLOSED = "C";

        /** TBACCOUNTS.AccountStatus-ийн идэвхтэй дансны утга. */
        private static final String ACCOUNT_STATUS_ACTIVE = "A";

        /** ЗМС-ийн зээлийн гэрээний дугаарын хамгийн бага урт. */
        private static final int CONTRACT_NO_MIN_LENGTH = 10;

        /** IN (...) жагсаалтын нэг хэсгийн хэмжээ. SQL Server-ийн 2100 параметрийн хязгаараас доогуур. */
        static final int IN_CLAUSE_CHUNK = 1000;

        /** Мөнгөн дүнгийн 0 утга, таслалаас хойш 2 оронтой. */
        private static final BigDecimal AMOUNT_ZERO = new BigDecimal("0.00");

        /** ЗМС рүү илгээхэд эх сангаас олдоогүй заавал текст талбарын орлуулах утга. */
        private static final String MISSING = "-";

        // Протокол 10.2: YYYY-MM-DD HH:mm:ss.SSSSSS
        private static final DateTimeFormatter PAYMENT_DATE_FORMAT = DateTimeFormatter
                        .ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS");

        // Протоколын хавсралтын кодууд (Annex 5, 6, 7, 8, 9, 10, 11, 12) эх сангийн хүснэгтүүдэд байхгүй тул
        // тохиргооноос авна. Утгуудыг application.properties-д ЗМС-ийн хавсралтын дагуу тохируулна.
        @Value("${sain.loan.provenance}")
        private String loanProvenance;

        @Value("${sain.loan.currency}")
        private String loanCurrency;

        @Value("${sain.loan.sector}")
        private String loanSector;

        @Value("${sain.loan.class}")
        private String loanClass;

        @Value("${sain.loan.type}")
        private String loanTypeCode;

        @Value("${sain.loan.schedule-type}")
        private String loanScheduleType;

        @Value("${sain.loan.status.active}")
        private String loanStatusActive;

        @Value("${sain.loan.status.closed}")
        private String loanStatusClosed;

        @Value("${sain.loan.decide-status}")
        private String loanDecideStatus;

        // Хуулийн этгээдийн Annex 16 (ажиллагсдын тоо), Annex 1 (хариуцлагын хэлбэр), Annex 2 (үнэлгээ хийсэн
        // байгууллага) утгууд. TBCUSTOMERS-д багана байхгүй тул тохиргооноос авна.
        @Value("${sain.org.numof-employee}")
        private String orgNumOfEmployee;

        @Value("${sain.org.company-type}")
        private String orgCompanyType;

        @Value("${sain.org.rate-agency}")
        private String orgRateAgency;

        @Value("${sain.org.rating}")
        private String orgRateValue;

        @Value("${sain.customer.bank-relation}")
        private String customerBankRelation;

        @Value("${look.back.hours}")
        private int lookbackHours;

        private final CustomerRepository customerRepository;
        private final AccountRepository accountRepository;
        private final LoanInstallmentRepository loanInstallmentRepository;
        private final LoanRepaymentRepository loanRepaymentRepository;
        private final SainUploadLogRepository uploadLogRepository;

        /**
         * Нийлүүлэх мэдээллийн нэгдсэн жагсаалт: ЗМС рүү хараахан илгээгдээгүй шинэ зээл, хаагдсан зээл,
         * эргэн төлөлт гурвыг нэг дуудалтаар, төрлөөр нь ялгаж буцаана. Мөр бүр нэг дансанд харгалзана:
         * нэг харилцагч хэд хэдэн зээлээр, мөн өөр өөр төрлөөр давхар орж болно (ж: хоёр шинэ зээл авсан,
         * эсвэл шинэ зээл авчихаад тэр дороо төлөлт хийсэн).
         *
         * Мөр нь амжилттай илгээгдэх хүртэл жагсаалтад үлдэнэ (reportingStart харна уу), тиймээс дэлгэцийг
         * хэдэн өдөр нээгээгүй ч өөрчлөлт алдагдахгүй.
         *
         * Жагсаалт нь зөвхөн дэлгэцэд харуулах хураангуйг буцаана — ЗМС рүү илгээх бүтэн payload нь
         * хэдэн МБ хүрдэг тул илгээх товч дарахад сонгосон мөрүүд дээр л угсарна (buildForUpload).
         */
        public List<RecentCustomerData> buildForRecentChanges() {
                LocalDateTime since = reportingStart();

                List<Account> newAccounts = accountRepository.findPendingNewLoans(since, ChangeType.NEW_LOAN.name());
                List<Account> closedAccounts = accountRepository.findPendingClosedLoans(since, ACCOUNT_STATUS_CLOSED,
                                ChangeType.CLOSED_LOAN.name());
                List<Account> repaidAccounts = pendingRepayments(since);
                log.info("{}-оос хойшхи илгээгдээгүй өөрчлөлт: шинэ={}, хаагдсан={}, эргэн төлөлт={}",
                                since, newAccounts.size(), closedAccounts.size(), repaidAccounts.size());

                List<MatchedAccount> pending = new ArrayList<>();
                pending.addAll(toMatched(newAccounts, ChangeType.NEW_LOAN));
                pending.addAll(toMatched(closedAccounts, ChangeType.CLOSED_LOAN));
                pending.addAll(toMatched(repaidAccounts, ChangeType.REPAYMENT));

                Map<String, Customer> customers = loadCustomers(
                                pending.stream().map(MatchedAccount::clientId).collect(Collectors.toSet()));

                return pending.stream()
                                .map(row -> toSummary(row, customers.get(row.clientId())))
                                .collect(Collectors.toList());
        }

        /**
         * Илгээгээгүй эргэн төлөлттэй зээлүүд. Banker төлөлт бүртгэхдээ дансны MODIFIEDON-ыг хөдөлгөдөггүй тул
         * MODIFIEDON-оор илрээгүй төлөлтийг гүйлгээнээс нь нэмж олно. Илгээх үеийнхтэй ижил unreportedPayments
         * шүүлтийг хэрэглэснээр жагсаалт ба ЗМС рүү явах төлөлт зөрөхгүй.
         */
        private List<Account> pendingRepayments(LocalDateTime since) {
                Map<String, Account> pending = new LinkedHashMap<>();
                accountRepository.findPendingRepayments(since, ACCOUNT_STATUS_ACTIVE)
                                .forEach(account -> pending.put(account.getAccountId(), account));

                Set<String> paidIds = new LinkedHashSet<>(loanRepaymentRepository.findAccountIdsPaidSince(since));
                paidIds.removeAll(pending.keySet());
                List<Account> paidAccounts = inChunks(paidIds, accountRepository::findAllById).stream()
                                .filter(account -> ACCOUNT_STATUS_ACTIVE.equals(account.getAccountStatus())
                                                && zeroIfNull(account.getBalance()).signum() > 0)
                                .toList();
                Set<String> activeIds = paidAccounts.stream().map(Account::getAccountId).collect(Collectors.toSet());
                Map<String, LoanLedger> ledgers = loadLedgers(activeIds);
                Map<String, SainUploadLog> lastReported = lastSuccessfulUploads(activeIds);
                paidAccounts.stream()
                                .filter(account -> !unreportedPayments(account, ledgers.get(account.getAccountId()),
                                                lastReported.get(account.getAccountId())).isEmpty())
                                .forEach(account -> pending.put(account.getAccountId(), account));
                return new ArrayList<>(pending.values());
        }

        /**
         * Жагсаалтаас сонгосон мөрүүдийн ЗМС payload-ыг угсарна. Харилцагч, данс, зээлийн хуваарийг тус
         * бүр нэг асуулгаар багцлан татдаг тул мөрийн тоо хэдэн зуу байлаа ч нийт 3 асуулгаар шийднэ.
         *
         * TBCUSTOMERS.CLIENTTYPE = "0" (хуулийн этгээд) бол /upload-entity-ийн бүтцээр, бусад тохиолдолд
         * иргэний /upload-citizen-ийн бүтцээр угсарна. Хариу нь оролтын дарааллаа хадгална.
         *
         * Мөр бүрд хоёр хэлбэр бэлдэнэ (SainUploadPayload харна уу): шинэ зээлдэгчийг бүтнээр нь бүртгэх add,
         * ЗМС-д бүртгэлтэй зээлдэгчийн зөвхөн өөрчлөлтийг илгээх update. Бүх мөрийг add-аар илгээдэг байсан тул
         * бүртгэлтэй зээлдэгчийн төлөлт, хаалт, шинэ зээл RTE1000 ("Тухайн зээлдэгч бүртгэгдсэн байна") өгдөг байв.
         */
        public List<SainUploadPayload> buildForUpload(List<RecentUploadItem> items) {
                if (items == null || items.isEmpty()) {
                        return List.of();
                }

                Set<String> clientIds = items.stream().map(RecentUploadItem::getClientId)
                                .filter(Objects::nonNull)
                                .collect(Collectors.toCollection(LinkedHashSet::new));
                Set<String> accountIds = items.stream().map(RecentUploadItem::getAccountId)
                                .filter(Objects::nonNull)
                                .collect(Collectors.toCollection(LinkedHashSet::new));

                Map<String, Customer> customers = loadCustomers(clientIds);
                Map<String, Account> accounts = inChunks(accountIds, accountRepository::findAllById).stream()
                                .collect(Collectors.toMap(Account::getAccountId, Function.identity(), (a, b) -> a));
                Map<String, LoanLedger> ledgers = loadLedgers(accountIds);
                Set<String> registeredClients = new HashSet<>(
                                inChunks(clientIds, uploadLogRepository::findRegisteredClientIds));
                Map<String, SainUploadLog> lastReported = lastSuccessfulUploads(accountIds);
                // Ижил багцад NEW_LOAN-оор илгээгдэх данс: бүтэн payload нь бүх төлөлтийг агуулна.
                Set<String> newLoansInBatch = items.stream()
                                .filter(item -> ChangeType.NEW_LOAN.name().equals(item.getChangeType()))
                                .map(RecentUploadItem::getAccountId)
                                .filter(Objects::nonNull)
                                .collect(Collectors.toSet());

                return items.stream().map(item -> {
                        Customer customer = customers.get(item.getClientId());
                        if (customer == null) {
                                // Нэг мөрөөс болж багцын бусад мөр илгээгдэхгүй үлдэх ёсгүй.
                                return SainUploadPayload.failed(item.getClientId(), item.getAccountId(),
                                                item.getChangeType(), customerNotFound(item.getClientId()));
                        }
                        Account loanAccount = accounts.get(item.getAccountId());
                        LoanLedger ledger = ledgers.getOrDefault(item.getAccountId(), LoanLedger.EMPTY);
                        boolean legalEntity = isLegalEntity(customer);
                        Object loanUpdate = loanAccount == null ? null
                                        : buildLoanForUpdate(item.getChangeType(), loanAccount, ledger,
                                                        newLoansInBatch.contains(item.getAccountId()),
                                                        lastReported.get(item.getAccountId()));
                        return new SainUploadPayload(
                                        legalEntity ? null : buildCustomerData(customer, loanAccount, ledger, true),
                                        legalEntity ? buildEntityData(customer, loanAccount, ledger) : null,
                                        loanUpdate == null ? null : buildCustomerUpdate(customer, legalEntity, loanUpdate),
                                        registeredClients.contains(item.getClientId()),
                                        item.getClientId(),
                                        item.getAccountId(),
                                        item.getChangeType(),
                                        customer.getClientType(),
                                        loanAccount == null ? null : loanAccount.getModifiedOn(),
                                        loanAccount == null ? null : loanAccount.getBalance(),
                                        null);
                }).collect(Collectors.toList());
        }

        /** Данс бүрийн хамгийн сүүлийн амжилттай илгээлт. */
        private Map<String, SainUploadLog> lastSuccessfulUploads(Collection<String> accountIds) {
                return inChunks(accountIds, uploadLogRepository::findBySuccessTrueAndAccountIdIn).stream()
                                .collect(Collectors.toMap(SainUploadLog::getAccountId, Function.identity(),
                                                BinaryOperator.maxBy(Comparator.comparing(SainUploadLog::getUploadedOn,
                                                                Comparator.nullsFirst(Comparator.naturalOrder())))));
        }

        /**
         * ЗМС-д бүртгэлтэй зээлдэгчийн customer_data (action = update). xml_to_json_documentation-ийн дагуу
         * зөвхөн түлхүүр (иргэн: c_civil_id, хуулийн этгээд: o_c_regnum) ба зээлийн мэдээлэл явна — нэр, хаяг
         * зэргийг дахин илгээхгүй.
         */
        private CustomerUpdateData buildCustomerUpdate(Customer customer, boolean legalEntity, Object loan) {
                CustomerUpdateData.CustomerUpdateDataBuilder update = CustomerUpdateData.builder()
                                .action(CustomerUpdateData.ACTION)
                                .loanInformation(List.of(loan));
                if (legalEntity) {
                        update.regnum(customer.getOrgPinId());
                } else if (customer.getCivilId() != null && !customer.getCivilId().isBlank()) {
                        update.civilId(customer.getCivilId());
                } else {
                        update.regnum(customer.getPinId());
                }
                return update.build();
        }

        /**
         * Бүртгэлтэй зээлдэгчид илгээх зээлийн блок.
         * <ul>
         * <li>Шинэ зээл: бүтэн LoanInformation (action = add), add хэлбэртэй яг ижил.</li>
         * <li>Данс одоо хаагдсан: xml_to_json_documentation-ийн "Зээл хаах" жишээ.</li>
         * <li>Бусад (эргэн төлөлт): шинэ үлдэгдэл ба ЗМС рүү хараахан очоогүй төлөлтүүд.</li>
         * </ul>
         * Хаалт, төлөлтийг жагсаалтын төрлөөр биш дансны одоогийн төлвөөр сонгоно: жагсаалтад "эргэн төлөлт"
         * гэж гарсан зээл илгээх үед бүрэн хаагдсан байж болно.
         */
        private Object buildLoanForUpdate(String changeType, Account account, LoanLedger ledger,
                        boolean newLoanInBatch, SainUploadLog lastReported) {
                if (ChangeType.NEW_LOAN.name().equals(changeType)) {
                        return buildLoanInformation(account, ledger);
                }
                if (isClosed(account)) {
                        return LoanUpdate.builder()
                                        .action(LoanUpdate.ACTION)
                                        .contractNo(contractNo(account))
                                        .balanceLcy(AMOUNT_ZERO)
                                        .balanceFcy(AMOUNT_ZERO)
                                        .interestBalanceLcy(AMOUNT_ZERO)
                                        .interestBalanceFcy(AMOUNT_ZERO)
                                        .additionalInterestBalanceLcy(AMOUNT_ZERO)
                                        .additionalInterestBalanceFcy(AMOUNT_ZERO)
                                        .status(loanStatusClosed)
                                        .decideStatus(loanDecideStatus)
                                        .paidDate(paidDate(account))
                                        .build();
                }
                List<LoanPayment> payments = newLoanInBatch ? List.of()
                                : unreportedPayments(account, ledger, lastReported);
                return LoanUpdate.builder()
                                .action(LoanUpdate.ACTION)
                                .contractNo(contractNo(account))
                                .balanceLcy(amount(account.getBalance()))
                                .balanceFcy(AMOUNT_ZERO)
                                .interestBalanceLcy(amount(account.getInterestBalance()))
                                .interestBalanceFcy(AMOUNT_ZERO)
                                .additionalInterestBalanceLcy(amount(account.getPenaltyBalance()))
                                .additionalInterestBalanceFcy(AMOUNT_ZERO)
                                .loanTransactions(payments.isEmpty() ? null
                                                : LoanTransactionsUpdate.builder().loanPayment(payments).build())
                                .build();
        }

        /**
         * ЗМС рүү хараахан очоогүй төлөлтүүд. Илгээсэн төлөлтийг дахин илгээвэл DBE1021 ("Шинээр нэмж буй
         * зээлийн төлөлт давхардаж байна") алдаа өгнө.
         *
         * Сүүлийн амжилттай илгээлтээс хойш бүртгэгдсэн, эсвэл үлдэгдлийг тухайн үеийнхээс (ACCOUNTBALANCE)
         * доош буулгасан төлөлт шинэ гэж тооцогдоно. Хоёр дахь нөхцөл нь payload угсарсны дараа, илгээж
         * дуусахаас өмнө орсон төлөлтийг алдахгүй. Хуучин бүртгэлд ACCOUNTBALANCE хоосон байж болно.
         */
        private List<LoanPayment> unreportedPayments(Account account, LoanLedger ledger, SainUploadLog lastReported) {
                List<AppliedRepayment> applied = applyRepayments(account, ledger);
                if (lastReported != null && lastReported.getUploadedOn() != null) {
                        LocalDateTime reportedOn = lastReported.getUploadedOn();
                        BigDecimal reportedBalance = lastReported.getAccountBalance();
                        applied = applied.stream()
                                        .filter(row -> row.recordedOn().isAfter(reportedOn)
                                                        || (reportedBalance != null && row.repayment().principal().signum() > 0
                                                                        && row.balanceAfter().compareTo(reportedBalance) < 0))
                                        .toList();
                }
                return applied.stream().map(this::toLoanPayment).collect(Collectors.toList());
        }

        /** TBCUSTOMERS.CLIENTTYPE = "0" бол хуулийн этгээд (CustomerService.CLIENT_TYPE_LEGAL_ENTITY). */
        private boolean isLegalEntity(Customer customer) {
                return CustomerService.CLIENT_TYPE_LEGAL_ENTITY.equals(customer.getClientType());
        }

        /**
         * Харилцагчийн дугаараар (POST /api/send-data) гараар татах. Өөрчлөлтийн төрөл хамаарахгүй тул
         * идэвхтэй данснуудаас, тэдгээр байхгүй бол хамгийн сүүлд нээгдсэн дансыг сонгоно.
         */
        public List<CustomerData> buildForClients(List<String> clientIds) {
                List<String> distinctIds = clientIds.stream().distinct().collect(Collectors.toList());
                if (distinctIds.isEmpty()) {
                        return List.of();
                }

                Map<String, Customer> customers = loadCustomers(distinctIds);
                Map<String, List<Account>> accountsByClient = inChunks(distinctIds, accountRepository::findByClientIdIn)
                                .stream()
                                .collect(Collectors.groupingBy(Account::getClientId));

                // Аль зээлийг илгээхээ эхлээд тодорхойлоод, дараа нь хуваарь, төлөлтийг нь цуг татна.
                Map<String, Account> loanByClient = new LinkedHashMap<>();
                for (String clientId : distinctIds) {
                        List<Account> accounts = accountsByClient.getOrDefault(clientId, List.of());
                        List<Account> activeAccounts = accounts.stream()
                                        .filter(account -> ACCOUNT_STATUS_ACTIVE.equals(account.getAccountStatus()))
                                        .collect(Collectors.toList());
                        latestAccount(activeAccounts.isEmpty() ? accounts : activeAccounts)
                                        .ifPresent(account -> loanByClient.put(clientId, account));
                }
                Map<String, LoanLedger> ledgers = loadLedgers(loanByClient.values().stream()
                                .map(Account::getAccountId).collect(Collectors.toSet()));

                return distinctIds.stream().map(clientId -> {
                        // Зөвхөн илгээж буй зээлийн хуваарь: өөр зээлийнхийг нэг гэрээнд нийлүүлж болохгүй.
                        Account loanAccount = loanByClient.get(clientId);
                        LoanLedger ledger = loanAccount == null ? LoanLedger.EMPTY
                                        : ledgers.getOrDefault(loanAccount.getAccountId(), LoanLedger.EMPTY);
                        return buildCustomerData(requireCustomer(clientId, customers), loanAccount, ledger,
                                        loanAccount != null);
                }).collect(Collectors.toList());
        }


        /**
         * Жагсаалтын эхлэх цэг. Өмнө нь "одоогоос lookbackHours цагийн өмнө" байсан тул тэр хугацаанд
         * илгээгээгүй өөрчлөлт жагсаалтаас бүрмөсөн гарч, ЗМС рүү хэзээ ч очдоггүй байв.
         *
         * Одоо эхлэх цэг нь ЗМС рүү анх илгээсэн цагаас lookbackHours-ийн өмнө тогтмол байна: анхны илгээлтийн
         * үед дэлгэцэд харагдаж байсан бүх мөр болон түүнээс хойшхи бүх өөрчлөлт илгээгдэх хүртэл жагсаалтад
         * үлдэнэ. Хэзээ ч илгээгээгүй (шинэ суулгасан) үед хуучин шигээ сүүлийн lookbackHours цагийг харуулна —
         * ингэснээр хуучин бүх зээлээр жагсаалт дүүрэхгүй.
         */
        LocalDateTime reportingStart() {
                LocalDateTime firstUpload = uploadLogRepository.findFirstUploadedOn();
                LocalDateTime anchor = firstUpload == null ? LocalDateTime.now() : firstUpload;
                return anchor.minusHours(lookbackHours);
        }

        /**
         * Данс бүрийг тусдаа мөр болгоно. Нэг харилцагч хугацаандаа хэд хэдэн зээл авсан (эсвэл хаасан,
         * төлсөн) бол зээл бүр ЗМС рүү тус тусдаа илгээгдэх ёстой. Илгээлтийн бүртгэл болон жагсаалтаас
         * хасах шүүлт аль аль нь данс + өөрчлөлтийн төрлөөр ажилладаг тул нэгтгэх шаардлагагүй.
         */
        private List<MatchedAccount> toMatched(List<Account> accounts, ChangeType changeType) {
                Map<String, Account> byAccountId = new LinkedHashMap<>();
                for (Account account : accounts) {
                        byAccountId.putIfAbsent(account.getAccountId(), account);
                }
                return byAccountId.values().stream()
                                .map(account -> new MatchedAccount(changeType, account.getClientId(), account))
                                .collect(Collectors.toList());
        }

        private RecentCustomerData toSummary(MatchedAccount matched, Customer customer) {
                if (customer == null) {
                        log.warn("TBCUSTOMERS-д харилцагч олдсонгүй: clientId={}, данс={}", matched.clientId(),
                                        matched.account().getAccountId());
                }
                return RecentCustomerData.builder()
                                .changeType(matched.changeType().name())
                                .accountId(matched.account().getAccountId())
                                .clientId(matched.clientId())
                                .customerName(customer == null ? null : customer.getClientName())
                                .regnum(customer == null ? null : customer.getPinId())
                                .civilId(customer == null ? null : customer.getCivilId())
                                .phone(customer == null ? null
                                                : firstNotBlank(customer.getMobile(), customer.getPhone1()))
                                .balance(matched.account().getBalance())
                                .build();
        }

        private Map<String, Customer> loadCustomers(Collection<String> clientIds) {
                return inChunks(clientIds, customerRepository::findAllById).stream()
                                .collect(Collectors.toMap(Customer::getCustomerId, Function.identity(), (a, b) -> a));
        }

        private Map<String, LoanLedger> loadLedgers(Collection<String> accountIds) {
                Map<String, List<LoanInstallment>> installments = inChunks(accountIds,
                                loanInstallmentRepository::findByAccountIdIn).stream()
                                .collect(Collectors.groupingBy(LoanInstallment::getAccountId));
                Map<String, List<LoanRepayment>> repayments = inChunks(accountIds,
                                loanRepaymentRepository::findByAccountIdIn).stream()
                                .collect(Collectors.groupingBy(LoanRepayment::accountId));
                return accountIds.stream().filter(Objects::nonNull).distinct()
                                .collect(Collectors.toMap(Function.identity(),
                                                id -> new LoanLedger(installments.getOrDefault(id, List.of()),
                                                                repayments.getOrDefault(id, List.of()))));
        }

        /**
         * SQL Server нэг асуулгад 2100-аас олон параметр зөвшөөрдөггүй. Илгээгдээгүй мөрүүд хугацаагаар
         * хязгаарлагдахгүй хуримтлагдаж болох тул IN (...) асуулгыг IN_CLAUSE_CHUNK хэмжээгээр хэсэглэн
         * ажиллуулна. null ID-г алгасна.
         */
        private static <T> List<T> inChunks(Collection<String> ids, Function<List<String>, List<T>> query) {
                List<String> distinct = ids.stream().filter(Objects::nonNull).distinct().toList();
                List<T> result = new ArrayList<>();
                for (int from = 0; from < distinct.size(); from += IN_CLAUSE_CHUNK) {
                        result.addAll(query.apply(distinct.subList(from,
                                        Math.min(from + IN_CLAUSE_CHUNK, distinct.size()))));
                }
                return result;
        }

        private Customer requireCustomer(String clientId, Map<String, Customer> customers) {
                Customer customer = customers.get(clientId);
                if (customer == null) {
                        throw new ResourceNotFoundException(customerNotFound(clientId));
                }
                return customer;
        }

        private static String customerNotFound(String clientId) {
                return "Харилцагч олдсонгүй, id: " + clientId;
        }

        private Optional<Account> latestAccount(List<Account> accounts) {
                return accounts.stream().max(Comparator.comparing(Account::getCreatedOn,
                                Comparator.nullsFirst(Comparator.naturalOrder())));
        }


        /** Зээлийн мэдээллийн блок. Иргэн болон хуулийн этгээдийн бүтцэд яг ижил тул хуваалцана. */
        private LoanInformation buildLoanInformation(Account loanAccount, LoanLedger ledger) {
                boolean closed = loanAccount != null && isClosed(loanAccount);
                LoanInformation loanInformation = loanAccount == null ? null
                                : LoanInformation.builder()
                                                .action("add")
                                                .contractDate(loanAccount.getOpenDate() == null ? null
                                                                : loanAccount.getOpenDate().toLocalDate())
                                                .contractNo(contractNo(loanAccount))
                                                .amountLcy(amount(loanAccount.getAppliedAmount()))
                                                .balanceLcy(amount(loanAccount.getBalance()))
                                                .interestBalanceLcy(amount(loanAccount.getInterestBalance()))
                                                .additionalInterestBalanceLcy(amount(loanAccount.getPenaltyBalance()))
                                                // Зээлүүд төгрөгөөр олгогддог тул валютын дүнгүүд 0, ханш 1 байна.
                                                .amountFcy(AMOUNT_ZERO)
                                                .balanceFcy(AMOUNT_ZERO)
                                                .interestBalanceFcy(AMOUNT_ZERO)
                                                .additionalInterestBalanceFcy(AMOUNT_ZERO)
                                                .currencyRate(amount(BigDecimal.ONE))
                                                .currency(loanCurrency)
                                                .loanProvenance(loanProvenance)
                                                .sector(loanSector)
                                                .loanClass(loanClass)
                                                .type(loanTypeCode)
                                                .interestRate(amount(loanAccount.getInterestRate()))
                                                .additionalInterestRate(amount(loanAccount.getExcessRate()))
                                                // TBACCOUNTS-д шимтгэл, хураамжийн багана байхгүй тул 0.
                                                .commission(AMOUNT_ZERO)
                                                .fee(AMOUNT_ZERO)
                                                .startedDate(loanAccount.getOpenDate())
                                                .expDate(maturityDate(loanAccount))
                                                .status(closed ? loanStatusClosed : loanStatusActive)
                                                // Протокол 7.24, 7.25: зээл хаах үед л бөглөнө.
                                                .decideStatus(closed ? loanDecideStatus : null)
                                                .paidDate(closed ? paidDate(loanAccount) : null)
                                                .loanTransactions(LoanTransactions.builder()
                                                                .loanScheduleType(loanScheduleType)
                                                                // Хуваарь өөрчлөгдсөн эсэхийг мэдэх боломжгүй тул 0.
                                                                .loanScheduleStatus("0")
                                                                .loanSchedule(sortByInstallmentId(ledger.installments()).stream()
                                                                                .map(this::toLoanSchedule)
                                                                                .collect(Collectors.toList()))
                                                                .loanPayment(applyRepayments(loanAccount, ledger).stream()
                                                                                .map(this::toLoanPayment)
                                                                                .collect(Collectors.toList()))
                                                                .build())
                                                .build();
                return loanInformation;
        }

        /**
         * Хуулийн этгээдийн ЗМС payload (/upload-entity). Зээлийн хэсэг нь иргэнийхтэй яг ижил тул
         * buildLoanInformation-ыг хуваалцана.
         *
         * Анхаар: o_state_regnum, o_numof_employee, o_company_type, o_orgrate, o_ceo-гийн дэлгэрэнгүй,
         * хувьцаа эзэмшигчид гэсэн протоколын заавал талбарууд TBCUSTOMERS-д багана байхгүй тул
         * тохиргоо/хоосон утгаар явна — ЗМС-д илгээхээс өмнө эдгээрийг эх сандаа нэмэх шаардлагатай.
         */
        private EntityData buildEntityData(Customer customer, Account loanAccount,
                        LoanLedger ledger) {

                LoanInformation loanInformation = buildLoanInformation(loanAccount, ledger);

                return EntityData.builder()
                                .action("add")
                                // TBCUSTOMERS-д улсын бүртгэлийн дугаарын багана байхгүй.
                                .stateRegnum(MISSING)
                                .regnum(customer.getOrgPinId())
                                .customerName(dashIfBlank(customer.getClientName()))
                                .isForeign(0)
                                .birthdate(customer.getBirthDate())
                                .address(buildEntityAddress(customer))
                                .phone(dashIfBlank(firstNotBlank(customer.getMobile(), customer.getPhone1())))
                                .email(customer.getEmail() == null || customer.getEmail().isBlank()
                                                ? "nomail@gmail.com"
                                                : customer.getEmail())
                                .numOfEmployee(orgNumOfEmployee)
                                .companyType(orgCompanyType)
                                .orgRate(OrgRate.builder()
                                                .agency(orgRateAgency)
                                                .rating(orgRateValue == null ? "0.0" : orgRateValue)
                                                .build())
                                // TBCUSTOMERS-д зөвхөн DIRECTORNAME байгаа тул бусад талбар хоосон.
                                .ceo(OrgCeo.builder()
                                                .firstname(dashIfBlank(customer.getDirectorName()))
                                                .lastname(MISSING)
                                                .familyname(MISSING)
                                                .address(MISSING)
                                                .phone(MISSING)
                                                .isForeign(0)
                                                .build())
                                .numOfShareholderOrg(0)
                                .numOfShareholderCustomer(0)
                                .bankRelation(CustomerBankRelation.builder()
                                                .action("add")
                                                .relation(customerBankRelation)
                                                .build())
                                .loanInformation(loanInformation == null ? null : List.of(loanInformation))
                                .build();
        }

        /** Хуулийн этгээдийн хаяг — иргэнийхтэй ижил эх өгөгдөл, зөвхөн байрны талбарын нэр өөр. */
        private EntityAddress buildEntityAddress(Customer customer) {
                CustomerAddress citizenAddress = buildAddress(customer);
                return EntityAddress.builder()
                                .addressFull(citizenAddress.getAddressFull())
                                .aimagCityName(citizenAddress.getAimagCityName())
                                .aimagCityCode(citizenAddress.getAimagCityCode())
                                .soumDistrictName(citizenAddress.getSoumDistrictName())
                                .soumDistrictCode(citizenAddress.getSoumDistrictCode())
                                .bagKhorooName(citizenAddress.getBagKhorooName())
                                .bagKhorooCode(citizenAddress.getBagKhorooCode())
                                .streetName(citizenAddress.getStreetName())
                                .regionName(citizenAddress.getRegionName())
                                .townName(citizenAddress.getTownName())
                                .apartmentName(citizenAddress.getApartmentName())
                                .zipcode(citizenAddress.getZipcode())
                                .build();
        }
        /**
         * ЗМС рүү илгээх нэг харилцагчийн payload.
         *
         * @param loanAccount  зээлийн мэдээлэлд ашиглах данс, байхгүй бол null.
         * @param ledger       уг зээлийн хуваарь ба бодит төлөлтүүд.
         * @param hasAccounts  харилцагчид ямар нэг данс байгаа эсэх (o_c_customer_bank_relation-д хэрэгтэй).
         */
        private CustomerData buildCustomerData(Customer customer, Account loanAccount,
                        LoanLedger ledger, boolean hasAccounts) {

                LoanInformation loanInformation = buildLoanInformation(loanAccount, ledger);

                return CustomerData.builder()
                                .action("add")
                                .civilId(customer.getCivilId())
                                .regnum(customer.getPinId())
                                .customerName(dashIfBlank(customer.getClientName()))
                                .lastname(dashIfBlank(customer.getFirstName()))
                                .familyname(dashIfBlank(customer.getFamilyName()))
                                .isForeign(0)
                                .birthdate(customer.getBirthDate())
                                .address(buildAddress(customer))
                                .phone(dashIfBlank(firstNotBlank(customer.getMobile(), customer.getPhone1())))
                                .email(customer.getEmail() == null || customer.getEmail().isBlank()
                                                ? "nomail@gmail.com"
                                                : customer.getEmail())
                                .taxNumber(customer.getOrgPinId())
                                // TBCUSTOMERS-д гэр бүлийн гишүүдийн тоо талбар байхгүй тул одоогоор тогтмол.
                                .familyNumOfMembers(2)
                                // Ажил эрхлэлтийн мэдээлэл эх сангаас гардаггүй. 1 гэж илгээвэл протоколын
                                // дагуу c_job объект заавал болох тул (CDE1033) 0 гэж илгээнэ.
                                .isEmployed(0)
                                .loanInformation(loanInformation == null ? null : List.of(loanInformation))
                                .bankRelation(CustomerBankRelation.builder()
                                                .action("add")
                                                .relation(hasAccounts ? customerBankRelation : null)
                                                .build())
                                .build();
        }

        /**
         * Хаягийг зөвхөн TBCUSTOMERS-ийн задалсан багануудаас бүрдүүлнэ. Код нь ХУР (*_XYP) код бөгөөд бүртгэх үед
         * (CustomerService) болон миграцлагдсан мөрүүдэд эхлэх үед (CustomerAddressBackfill) хадгалагдсан байна.
         * Хоосон текст талбаруудыг "-"-ээр бөглөнө.
         */
        private CustomerAddress buildAddress(Customer customer) {
                return CustomerAddress.builder()
                                .addressFull(dashIfBlank(customer.getAddress1()))
                                .aimagCityName(dashIfBlank(customer.getAimagCityName()))
                                .aimagCityCode(dashIfBlank(customer.getAimagCityCode()))
                                .soumDistrictName(dashIfBlank(customer.getSoumDistrictName()))
                                .soumDistrictCode(dashIfBlank(customer.getSoumDistrictCode()))
                                .bagKhorooName(dashIfBlank(customer.getBagKhorooName()))
                                .bagKhorooCode(dashIfBlank(customer.getBagKhorooCode()))
                                .streetName(dashIfBlank(customer.getStreetName()))
                                .apartmentName(customer.getAddress2())
                                .build();
        }

        private static boolean isClosed(Account account) {
                return ACCOUNT_STATUS_CLOSED.equals(account.getAccountStatus());
        }

        /**
         * Зээлийн гэрээний дугаар (o_c_loan_contractno) — зээлийг ЗМС-д таних түлхүүр тул add, update хоёрт
         * яг ижил байх ёстой. Протокол 7.3: зээлийн дансны дугаар байхгүй бол давхардахгүй код үүсгэнэ гэсэн
         * тул TBACCOUNTS.ContractId хоосон үед дансны дугаарыг ашиглана.
         */
        private static String contractNo(Account account) {
                return contractNo(firstNotBlank(account.getContractId(), account.getAccountId()));
        }

        /** Протокол 7.25: зээл төлөгдөж дууссан огноо — төлөв өөрчлөгдсөн огноо, байхгүй бол сүүлд өөрчлөгдсөн. */
        private static LocalDate paidDate(Account account) {
                return toLocalDate(account.getStatusDate() != null ? account.getStatusDate() : account.getModifiedOn());
        }

        /** ЗМС рүү илгээх үед эх сангаас олдоогүй заавал текст талбарыг "-"-ээр бөглөнө. */
        private static String dashIfBlank(String value) {
                return value == null || value.isBlank() ? MISSING : value;
        }

        /** ЗМС-ийн o_c_loan_contractno дор хаяж 10 тэмдэгт байх ёстой тул богино бол ард нь "0" нэмж 10 болгоно (ж: 47000011 → 4700001100). */
        private static String contractNo(String value) {
                if (value == null || value.isBlank()) {
                        return value;
                }
                String trimmed = value.trim();
                return trimmed.length() >= CONTRACT_NO_MIN_LENGTH ? trimmed
                                : trimmed + "0".repeat(CONTRACT_NO_MIN_LENGTH - trimmed.length());
        }

        /**
         * Зээлийн дуусах огноо: TBACCOUNTS.MatureDate, хоосон бол OpenDate дээр Term (сараар) нэмнэ.
         * Аль нэг нь байхгүй бол null (JSON-д "-" болно).
         */
        private static LocalDate maturityDate(Account account) {
                if (account.getMatureDate() != null) {
                        return account.getMatureDate().toLocalDate();
                }
                if (account.getOpenDate() == null || account.getTerm() == null) {
                        return null;
                }
                return account.getOpenDate().toLocalDate().plusMonths(account.getTerm());
        }

        /** ЗМС рүү илгээх мөнгөн дүн, хүүгийн утгыг таслалаас хойш 2 оронтой болгоно (ж: 100000.00). */
        private static BigDecimal amount(BigDecimal value) {
                return zeroIfNull(value).setScale(2, RoundingMode.HALF_UP);
        }

        /** amount()-тэй ижил, текст талбарт; утга байхгүй бол null (JSON-д "-" болно). */
        private static String amountText(BigDecimal value) {
                return value == null ? null : amount(value).toPlainString();
        }

        private static BigDecimal zeroIfNull(BigDecimal value) {
                return value == null ? BigDecimal.ZERO : value;
        }

        private static LocalDate toLocalDate(LocalDateTime value) {
                return value == null ? null : value.toLocalDate();
        }

        private static String firstNotBlank(String first, String second) {
                if (first != null && !first.isBlank()) {
                        return first;
                }
                return second;
        }

        /**
         * PRINCIPAL нь төлөгдөхөөр 0 болж буурдаг үлдэгдэл төлбөр тул хуваарийн анхны дүн ORIGINALPRINCIPAL-ийг
         * илгээнэ.
         */
        private LoanSchedule toLoanSchedule(LoanInstallment loanInstallment) {
                return LoanSchedule.builder()
                                .action("add")
                                .dueDate(loanInstallment.getDueDate() == null ? null
                                                : loanInstallment.getDueDate().toLocalDate().toString())
                                .principal(amountText(loanInstallment.getOriginalPrincipal() != null
                                                ? loanInstallment.getOriginalPrincipal()
                                                : loanInstallment.getPrincipal()))
                                .interest(amountText(loanInstallment.getInterest()))
                                .additional("0.00")
                                .balance(amountText(loanInstallment.getAfterBalance()))
                                .build();
        }

        /** Хуваарийг төлөлтийн дарааллаар (INSTALLMENTID: 1 = эхний төлөлт) эрэмбэлнэ. */
        private List<LoanInstallment> sortByInstallmentId(List<LoanInstallment> installments) {
                return installments.stream()
                                .sorted(Comparator.comparing(LoanInstallment::getInstallmentId,
                                                Comparator.nullsFirst(Comparator.naturalOrder())))
                                .collect(Collectors.toList());
        }

        /**
         * Бодит төлөлтүүдийг он цагийн дарааллаар, тус бүрийн дараах үлдэгдэл, хамаарах хуваарийн хамт буцаана.
         * Үлдэгдлийг дансны одоогийн үлдэгдлээс ухрааж тооцно.
         */
        private List<AppliedRepayment> applyRepayments(Account account, LoanLedger ledger) {
                List<LoanRepayment> repayments = ledger.repayments().stream()
                                .sorted(Comparator.comparing(LoanRepayment::paidAt))
                                .toList();
                List<LoanInstallment> schedule = sortByInstallmentId(ledger.installments());
                BigDecimal balance = repayments.stream().map(LoanRepayment::principal)
                                .reduce(zeroIfNull(account.getBalance()), BigDecimal::add);

                List<AppliedRepayment> result = new ArrayList<>(repayments.size());
                LocalDateTime previous = null;
                for (LoanRepayment repayment : repayments) {
                        LocalDateTime paidAt = repayment.paidAt();
                        if (previous != null && !paidAt.isAfter(previous)) {
                                // ЗМС төлөлтийг огноогоор нь ялгадаг тул яг ижил цагтайг ялгаатай болгоно.
                                paidAt = previous.plusNanos(1000);
                        }
                        previous = paidAt;
                        LocalDate dueDate = dueDateOf(repayment, balance, schedule);
                        balance = balance.subtract(repayment.principal());
                        result.add(new AppliedRepayment(repayment, paidAt, dueDate, balance));
                }
                return result;
        }

        /**
         * Протокол 10.3: төлөлт графикийн аль өдрийнхөд хамаарах. Төлөхийн өмнөх үлдэгдлээр хараахан бүрэн
         * төлөгдөөгүй эхний хуваарь. Үндсэн төлбөргүй (зөвхөн хүүтэй) хуваарийг үлдэгдлээр ялгах боломжгүй тул
         * төлсөн өдрөөс хойшхи хамгийн ойрыг нь авна.
         */
        private static LocalDate dueDateOf(LoanRepayment repayment, BigDecimal balanceBefore,
                        List<LoanInstallment> schedule) {
                LoanInstallment last = null;
                for (LoanInstallment installment : schedule) {
                        if (installment.getDueDate() == null || installment.getAfterBalance() == null) {
                                continue;
                        }
                        last = installment;
                        int remaining = installment.getAfterBalance().compareTo(balanceBefore);
                        boolean interestOnly = remaining == 0
                                        && zeroIfNull(installment.getOriginalPrincipal()).signum() == 0
                                        && !installment.getDueDate().toLocalDate().isBefore(repayment.paidOn());
                        if (remaining < 0 || interestOnly) {
                                break;
                        }
                }
                return last == null ? repayment.paidOn() : last.getDueDate().toLocalDate();
        }

        private LoanPayment toLoanPayment(AppliedRepayment applied) {
                return LoanPayment.builder()
                                .action("add")
                                .paymentDate(PAYMENT_DATE_FORMAT.format(applied.paidAt()))
                                .dueDate(applied.dueDate().toString())
                                .principal(amountText(applied.repayment().principal()))
                                .interest(amountText(applied.repayment().interest()))
                                // Протоколд торгуулийн тусдаа талбар байхгүй тул "бусад нэмэлт төлбөр"-т орно.
                                .additional(amountText(applied.repayment().penalty()))
                                .build();
        }

        /** Нэг зээлийн хуваарь ба Banker-т бүртгэгдсэн бодит төлөлтүүд. */
        private record LoanLedger(List<LoanInstallment> installments, List<LoanRepayment> repayments) {
                static final LoanLedger EMPTY = new LoanLedger(List.of(), List.of());
        }

        /** Бодит төлөлт, ЗМС рүү явах цаг, хамаарах графикийн өдөр, төлөлтийн дараах үлдэгдлийн хамт. */
        private record AppliedRepayment(LoanRepayment repayment, LocalDateTime paidAt, LocalDate dueDate,
                        BigDecimal balanceAfter) {
                LocalDateTime recordedOn() {
                        return repayment.createdOn() == null ? paidAt : repayment.createdOn();
                }
        }

        /** Шүүлтэд таарсан данс, түүний харилцагч, ямар өөрчлөлтийн улмаас таарсан төрөл. */
        private record MatchedAccount(ChangeType changeType, String clientId, Account account) {
        }
}
