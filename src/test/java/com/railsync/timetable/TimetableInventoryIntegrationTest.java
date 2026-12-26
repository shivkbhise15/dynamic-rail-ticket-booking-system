package com.railsync.timetable;

import com.railsync.api.ApiException;
import com.railsync.booking.BookingHoldService;
import com.railsync.booking.BookingView;
import com.railsync.booking.CreateHoldRequest;
import com.railsync.booking.HoldPassengerRequest;
import com.railsync.assistant.AssistantService;
import com.railsync.identity.AuthService;
import com.railsync.identity.LoginRequest;
import com.railsync.identity.RegisterRequest;
import com.railsync.inventory.CoachLayout;
import com.railsync.inventory.SeatAvailabilityService;
import com.railsync.inventory.SeatStatus;
import com.railsync.payment.CreatePaymentRequest;
import com.railsync.payment.PaymentCallbackRequest;
import com.railsync.payment.PaymentCallbackStatus;
import com.railsync.payment.PaymentWorkflowService;
import com.railsync.payment.SimulatedPaymentOutcome;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@SpringBootTest(properties = {"railsync.events.enabled=false", "railsync.availability.redis-listener=false"})
class TimetableInventoryIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("railsync_test")
            .withUsername("railsync")
            .withPassword("railsync");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired TrainSearchService trainSearchService;
    @Autowired SeatAvailabilityService seatAvailabilityService;
    @Autowired BookingHoldService bookingHoldService;
    @Autowired JdbcTemplate jdbc;
    @Autowired AuthService authService;
    @Autowired PaymentWorkflowService paymentWorkflow;
    @Autowired AssistantService assistantService;

    @Test
    void searchesSimulatedTrainAndReturnsOrderedRoute() {
        List<TrainSearchResult> results = trainSearchService.search("HYB", "MAS", LocalDate.now().plusDays(1));

        assertThat(results).hasSize(2);
        TrainSearchResult overnight = results.stream().filter(result -> result.trainNumber().equals("RS101")).findFirst().orElseThrow();
        assertThat(overnight.journeyDurationMinutes()).isEqualTo(780);
        assertThat(overnight.travelClasses()).contains("SLEEPER", "AC_3");
        assertThat(trainSearchService.route(overnight.trainId()))
                .extracting(RouteStop::stationCode).containsExactly("HYB", "BZA", "NLR", "MAS");
    }

    @Test
    void returnsSeatLayoutsAndRejectsReversedJourneySegments() {
        TrainSearchResult train = rs101();
        List<CoachLayout> coaches = seatAvailabilityService.layouts(train.trainId(), LocalDate.now().plusDays(1), 0, 3, "SLEEPER");

        assertThat(coaches).hasSize(1);
        assertThat(coaches.getFirst().seats()).hasSize(32);
        assertThat(coaches.getFirst().seats()).allMatch(seat -> seat.status() == SeatStatus.AVAILABLE);
        assertThatThrownBy(() -> seatAvailabilityService.layouts(train.trainId(), LocalDate.now().plusDays(1), 3, 0, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("origin before its destination");
    }

    @Test
    void allowsTheSameSeatOnAdjacentSegments() {
        TrainSearchResult train = rs101();
        UUID seatId = firstSleeperSeat(train.trainId(), LocalDate.now().plusDays(20));
        LocalDate date = LocalDate.now().plusDays(20);

        BookingView first = bookingHoldService.createHold("demo@railsync.local", "adjacent-a-" + UUID.randomUUID(),
                hold(train.trainId(), date, 0, 1, seatId));
        BookingView second = bookingHoldService.createHold("demo@railsync.local", "adjacent-b-" + UUID.randomUUID(),
                hold(train.trainId(), date, 1, 3, seatId));

        assertThat(first.status()).isEqualTo("HELD");
        assertThat(second.status()).isEqualTo("HELD");
    }

    @Test
    void onlyOneOfTenConcurrentOverlappingHoldsSucceeds() throws Exception {
        TrainSearchResult train = rs101();
        LocalDate date = LocalDate.now().plusDays(21);
        UUID seatId = firstSleeperSeat(train.trainId(), date);
        int requests = 10;
        CountDownLatch ready = new CountDownLatch(requests);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(requests)) {
            List<java.util.concurrent.Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                String key = "parallel-" + UUID.randomUUID();
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        bookingHoldService.createHold("demo@railsync.local", key, hold(train.trainId(), date, 0, 3, seatId));
                        return true;
                    } catch (ApiException exception) {
                        if (exception.status().value() == 409) return false;
                        throw exception;
                    }
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            long successes = 0;
            for (var future : futures) if (future.get(30, TimeUnit.SECONDS)) successes++;
            assertThat(successes).isEqualTo(1);
        }
    }

    @Test
    void reusesAnIdempotentHoldAndReleasesExpiredInventory() {
        TrainSearchResult train = rs101();
        LocalDate date = LocalDate.now().plusDays(22);
        UUID seatId = firstSleeperSeat(train.trainId(), date);
        CreateHoldRequest request = hold(train.trainId(), date, 0, 3, seatId);
        String key = "retry-" + UUID.randomUUID();

        BookingView first = bookingHoldService.createHold("demo@railsync.local", key, request);
        BookingView retry = bookingHoldService.createHold("demo@railsync.local", key, request);
        assertThat(retry.bookingId()).isEqualTo(first.bookingId());

        jdbc.update("UPDATE booking SET hold_expires_at = now() - interval '1 second' WHERE id = ?", first.bookingId());
        jdbc.update("UPDATE seat_reservation SET hold_expires_at = now() - interval '1 second' WHERE booking_id = ?", first.bookingId());
        BookingView replacement = bookingHoldService.createHold("demo@railsync.local", "replacement-" + UUID.randomUUID(), request);

        assertThat(bookingHoldService.get("demo@railsync.local", first.bookingId()).status()).isEqualTo("EXPIRED");
        assertThat(replacement.status()).isEqualTo("HELD");
    }

    @Test
    void registrationLoginAndJwtProfileWork() {
        String email = "user-" + UUID.randomUUID() + "@example.test";
        var registered = authService.register(new RegisterRequest(email, "a-strong-test-password", "Test User"));
        var loggedIn = authService.login(new LoginRequest(email, "a-strong-test-password"));
        assertThat(registered.profile().email()).isEqualTo(email);
        assertThat(registered.tokenType()).isEqualTo("Bearer");
        assertThat(loggedIn.profile().fullName()).isEqualTo("Test User");
        assertThat(loggedIn.accessToken()).isNotBlank();
    }

    @Test
    void successfulPaymentConfirmsAndFailedPaymentReleasesSeats() {
        TrainSearchResult train = rs101();
        LocalDate date = LocalDate.now().plusDays(23);
        UUID seatId = firstSleeperSeat(train.trainId(), date);
        BookingView held = bookingHoldService.createHold("demo@railsync.local", "payment-hold-" + UUID.randomUUID(),
                hold(train.trainId(), date, 0, 3, seatId));
        var payment = paymentWorkflow.initiate("demo@railsync.local", held.bookingId(), "payment-" + UUID.randomUUID(),
                new CreatePaymentRequest(SimulatedPaymentOutcome.SUCCESS));
        assertThat(payment.status()).isEqualTo("SUCCEEDED");
        assertThat(bookingHoldService.get("demo@railsync.local", held.bookingId()).status()).isEqualTo("CONFIRMED");

        LocalDate nextDate = date.plusDays(1);
        UUID secondSeat = firstSleeperSeat(train.trainId(), nextDate);
        BookingView secondHeld = bookingHoldService.createHold("demo@railsync.local", "failed-hold-" + UUID.randomUUID(),
                hold(train.trainId(), nextDate, 0, 3, secondSeat));
        var failed = paymentWorkflow.initiate("demo@railsync.local", secondHeld.bookingId(), "failed-payment-" + UUID.randomUUID(),
                new CreatePaymentRequest(SimulatedPaymentOutcome.FAILURE));
        assertThat(failed.status()).isEqualTo("FAILED");
        assertThat(bookingHoldService.get("demo@railsync.local", secondHeld.bookingId()).status()).isEqualTo("PAYMENT_FAILED");
    }

    @Test
    void duplicateSuccessfulCallbackIsIdempotent() {
        TrainSearchResult train = rs101();
        LocalDate date = LocalDate.now().plusDays(24);
        UUID seatId = firstSleeperSeat(train.trainId(), date);
        BookingView held = bookingHoldService.createHold("demo@railsync.local", "callback-hold-" + UUID.randomUUID(),
                hold(train.trainId(), date, 0, 3, seatId));
        var pending = paymentWorkflow.initiate("demo@railsync.local", held.bookingId(), "pending-payment-" + UUID.randomUUID(),
                new CreatePaymentRequest(SimulatedPaymentOutcome.PENDING));
        PaymentCallbackRequest callback = new PaymentCallbackRequest("gateway-callback-" + UUID.randomUUID(), PaymentCallbackStatus.SUCCEEDED);
        var first = paymentWorkflow.callback("demo@railsync.local", pending.paymentId(), callback);
        var duplicate = paymentWorkflow.callback("demo@railsync.local", pending.paymentId(), callback);
        assertThat(first.status()).isEqualTo("SUCCEEDED");
        assertThat(duplicate.status()).isEqualTo("SUCCEEDED");
        assertThat(bookingHoldService.get("demo@railsync.local", held.bookingId()).status()).isEqualTo("CONFIRMED");
    }

    @Test
    void mockAssistantUsesRealTrainAndSeatSearch() {
        var reply = assistantService.respond("Travel from Hyderabad to Chennai tomorrow, one passenger, prefer lower berth");
        assertThat(reply.provider()).isEqualTo("mock");
        assertThat(reply.parsedRequest().originCode()).isEqualTo("HYB");
        assertThat(reply.recommendations()).isNotEmpty();
        assertThat(reply.recommendations().getFirst().seatSuggestions()).allMatch(seat -> seat.berthType().equals("LOWER"));
    }

    private UUID firstSleeperSeat(UUID trainId, LocalDate date) {
        return seatAvailabilityService.layouts(trainId, date, 0, 3, "SLEEPER").getFirst().seats().getFirst().seatId();
    }

    private TrainSearchResult rs101() {
        return trainSearchService.search("HYB", "MAS", LocalDate.now().plusDays(1)).stream()
                .filter(result -> result.trainNumber().equals("RS101")).findFirst().orElseThrow();
    }

    private CreateHoldRequest hold(UUID trainId, LocalDate date, int from, int to, UUID seatId) {
        return new CreateHoldRequest(trainId, date, from, to, List.of(new HoldPassengerRequest("Test Passenger", seatId)));
    }
}
