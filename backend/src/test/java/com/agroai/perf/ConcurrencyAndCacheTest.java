package com.agroai.perf;

import com.agroai.config.FirebaseConfig;
import com.agroai.dto.InitializeProfileRequest;
import com.agroai.dto.RecordPaymentRequest;
import com.agroai.model.Farm;
import com.agroai.model.FarmMembership;
import com.agroai.model.FarmRole;
import com.agroai.model.FarmStatus;
import com.agroai.model.FarmVisibility;
import com.agroai.model.Field;
import com.agroai.model.FieldStatus;
import com.agroai.model.MembershipStatus;
import com.agroai.model.Notification;
import com.agroai.model.PaymentRecord;
import com.agroai.monitoring.CropImageService;
import com.agroai.monitoring.ImageStorage;
import com.agroai.monitoring.MonitoringAuthorizationService;
import com.agroai.repository.CursorPage;
import com.agroai.repository.FarmMembershipRepository;
import com.agroai.repository.FieldMonitoringRepository;
import com.agroai.repository.FieldRepository;
import com.agroai.repository.FirestoreFarmRepository;
import com.agroai.repository.FirestoreFieldAssignmentRepository;
import com.agroai.repository.FirestoreFieldMonitoringRepository;
import com.agroai.repository.FirestoreFieldRepository;
import com.agroai.repository.FirestoreNotificationRepository;
import com.agroai.repository.FirestorePaymentRepository;
import com.agroai.repository.FirestoreUserRepository;
import com.agroai.service.AgriculturalAnalysisService;
import com.agroai.service.AiInferenceClient;
import com.agroai.service.DiseaseAnalysisService;
import com.agroai.service.PaymentService;
import com.agroai.util.ConcurrentIo;
import com.agroai.util.KeyEncoder;
import com.agroai.util.ScopedTtlCache;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConcurrencyAndCacheTest {

    @Test
    void scopedTtlCacheEnforcesBoundsExpiryAndAccountIsolation() throws Exception {
        ScopedTtlCache<String, String> cache = new ScopedTtlCache<>("test", 4, 80, true);
        cache.put("farm1::userA", "OWNER");
        cache.put("farm1::userB", "OBSERVER");

        assertEquals(Optional.of("OWNER"), cache.get("farm1::userA"));
        assertEquals(Optional.of("OBSERVER"), cache.get("farm1::userB"));
        assertEquals(Optional.empty(), cache.get("farm2::userA"));

        assertEquals(2, cache.stats().hits());
        assertEquals(1, cache.stats().misses());

        // Bounded eviction when exceeding maxSize=4
        cache.put("k3", "v3");
        cache.put("k4", "v4");
        cache.put("k5", "v5");
        assertTrue(cache.stats().size() <= 4);

        // Prefix invalidation clears only target scope
        cache.invalidateIfPrefix("farm1::");
        assertEquals(Optional.empty(), cache.get("farm1::userA"));
        assertEquals(Optional.empty(), cache.get("farm1::userB"));

        // TTL expiration
        cache.put("exp", "val");
        assertEquals(Optional.of("val"), cache.get("exp"));
        Thread.sleep(100);
        assertEquals(Optional.empty(), cache.get("exp"));
        assertTrue(cache.stats().evictions() >= 1);
    }

    @Test
    void concurrentIoCapsParallelismPreservesOrderAndPropagatesMdc() {
        int maxConcurrency = 3;
        AtomicInteger active = new AtomicInteger();
        AtomicInteger peak = new AtomicInteger();
        MDC.put("requestId", "req-trace-123");
        try (ConcurrentIo io = new ConcurrentIo(maxConcurrency, Duration.ofSeconds(5))) {
            List<Integer> inputs = List.of(1, 2, 3, 4, 5, 6, 7, 8);
            List<String> outputs = io.mapBounded(inputs, n -> {
                int current = active.incrementAndGet();
                peak.accumulateAndGet(current, Math::max);
                try {
                    Thread.sleep(25);
                    return n + ":" + MDC.get("requestId");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                } finally {
                    active.decrementAndGet();
                }
            });
            assertEquals(8, outputs.size());
            assertTrue(peak.get() <= maxConcurrency, "Expected peak concurrency <= " + maxConcurrency + " but was " + peak.get());
            for (int i = 0; i < inputs.size(); i++) {
                assertEquals(inputs.get(i) + ":req-trace-123", outputs.get(i));
            }
        } finally {
            MDC.clear();
        }
    }

    @Test
    void concurrentIoEnforcesTimeoutAndThrows() {
        try (ConcurrentIo io = new ConcurrentIo(4, Duration.ofMillis(80))) {
            IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                    io.runAll(List.of(
                            () -> { try { Thread.sleep(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } return "slow1"; },
                            () -> { try { Thread.sleep(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } return "slow2"; }
                    )));
            assertTrue(ex.getMessage().contains("timed out"));
        }
    }

    @Test
    void repositoryCachesInvalidateImmediatelyOnWrites() {
        FirebaseConfig fb = mock(FirebaseConfig.class);
        when(fb.isInitialized()).thenReturn(false);
        when(fb.isConfigured()).thenReturn(false);
        MockEnvironment env = new MockEnvironment();

        // Farm cache invalidation
        ScopedTtlCache<String, Farm> farmCache = new ScopedTtlCache<>("farm", 100, 30_000, true);
        FirestoreFarmRepository farmRepo = new FirestoreFarmRepository(fb, env);
        farmRepo.setFarmCache(farmCache);
        Farm farm = new Farm("farm-cache-1", "Alpha", "owner-1", "uid_1", "Dhaka", "Dhaka", 5.0, FarmVisibility.PRIVATE);
        farmRepo.save(farm);
        assertEquals("Alpha", farmRepo.findById("farm-cache-1").orElseThrow().getName());
        assertEquals(1, farmCache.stats().misses());
        assertEquals("Alpha", farmRepo.findById("farm-cache-1").orElseThrow().getName());
        assertEquals(1, farmCache.stats().hits());

        // Write invalidates cache
        farm.setName("Alpha Updated");
        farmRepo.save(farm);
        assertEquals("Alpha Updated", farmRepo.findById("farm-cache-1").orElseThrow().getName());
        assertEquals(2, farmCache.stats().misses());

        // findByIds preserves order and deduplicates
        Farm farm2 = new Farm("farm-cache-2", "Beta", "owner-1", "uid_1", "Dhaka", "Dhaka", 3.0, FarmVisibility.PRIVATE);
        farmRepo.save(farm2);
        List<Farm> batched = farmRepo.findByIds(List.of("farm-cache-2", "farm-cache-1", "farm-cache-2", "missing"));
        assertEquals(List.of("farm-cache-2", "farm-cache-1"), batched.stream().map(Farm::getFarmId).toList());

        // Field cache invalidation
        ScopedTtlCache<String, com.agroai.model.Field> fieldCache = new ScopedTtlCache<>("field", 100, 30_000, true);
        FirestoreFieldRepository fieldRepo = new FirestoreFieldRepository(fb, env);
        fieldRepo.setFieldCache(fieldCache);
        com.agroai.model.Field f1 = new com.agroai.model.Field("farm-cache-1--f1", "f1", "farm-cache-1", "Old", 1.0);
        fieldRepo.save(f1);
        assertEquals("Old", fieldRepo.findById("farm-cache-1--f1").orElseThrow().getName());
        assertEquals("Old", fieldRepo.findByIds(List.of("farm-cache-1--f1")).get(0).getName());
        assertEquals(1, fieldCache.stats().hits());
        f1.setName("New");
        fieldRepo.save(f1);
        assertEquals("New", fieldRepo.findById("farm-cache-1--f1").orElseThrow().getName());

        // Membership cache invalidation on revoke
        ScopedTtlCache<String, FarmMembership> mbrCache = new ScopedTtlCache<>("membership", 100, 30_000, true);
        FarmMembershipRepository mbrRepo = new FarmMembershipRepository(fb, env);
        mbrRepo.setMembershipCache(mbrCache);
        mbrRepo.saveMembership(new FarmMembership(
                KeyEncoder.membershipDocId("farm-cache-1", "u1"), "farm-cache-1", "u1", FarmRole.MANAGER, MembershipStatus.ACTIVE));
        assertEquals(MembershipStatus.ACTIVE, mbrRepo.findMembership("farm-cache-1", "u1").orElseThrow().getStatus());
        assertEquals(MembershipStatus.ACTIVE, mbrRepo.findMembership("farm-cache-1", "u1").orElseThrow().getStatus());
        assertEquals(1, mbrCache.stats().hits());
        mbrRepo.revokeMembership("farm-cache-1", "u1");
        assertEquals(MembershipStatus.REVOKED, mbrRepo.findMembership("farm-cache-1", "u1").orElseThrow().getStatus());

        // Notification unread count cache invalidation
        ScopedTtlCache<String, Long> unreadCache = new ScopedTtlCache<>("unread", 100, 15_000, true);
        FirestoreNotificationRepository notifRepo = new FirestoreNotificationRepository(fb);
        notifRepo.setUnreadCountCache(unreadCache);
        Notification n1 = new Notification();
        n1.setId("n1");
        n1.setRecipientUid("u1");
        n1.setTitle("Hello");
        n1.setRead(false);
        notifRepo.save(n1);
        assertEquals(1L, notifRepo.countUnreadByRecipient("u1"));
        assertEquals(1L, notifRepo.countUnreadByRecipient("u1"));
        assertEquals(1, unreadCache.stats().hits());
        notifRepo.markAsRead("u1", "n1");
        assertEquals(0L, notifRepo.countUnreadByRecipient("u1"));
    }

    @Test
    void asyncDiseaseAnalysisIsIdempotentAndTransitionsRealLifecycle() throws Exception {
        FirebaseConfig fb = mock(FirebaseConfig.class);
        when(fb.isInitialized()).thenReturn(false);
        FirestoreFieldMonitoringRepository repo = new FirestoreFieldMonitoringRepository(fb);
        MonitoringAuthorizationService auth = mock(MonitoringAuthorizationService.class);
        com.agroai.model.Field field = new com.agroai.model.Field("farm-1--f1", "f1", "farm-1", "North", 2.0);
        when(auth.requireWriteAccess("farm-1", "f1", "owner-1")).thenReturn(field);
        when(auth.requireReadAccess("farm-1", "farm-1--f1", "owner-1")).thenReturn(field);
        when(auth.resolveActorRole("farm-1", "farm-1--f1", "owner-1")).thenReturn("OWNER");

        // Pre-seed image record so link update works
        repo.createWithActivity("field_images", "img-1",
                Map.of("imageId", "img-1", "farmId", "farm-1", "fieldId", "farm-1--f1",
                        "originalFilename", "leaf.jpg", "storageKey", "crop-images/img-1.jpg"),
                Map.of("eventId", "ev-img-1", "farmId", "farm-1", "fieldId", "farm-1--f1"));

        CropImageService images = mock(CropImageService.class);
        when(images.get("farm-1", "farm-1--f1", "img-1", "owner-1"))
                .thenReturn(new java.util.HashMap<>(Map.of("imageId", "img-1", "originalFilename", "leaf.jpg", "storageKey", "crop-images/img-1.jpg")));
        when(images.content("farm-1", "farm-1--f1", "img-1", "owner-1"))
                .thenReturn(new ImageStorage.StoredImage(new byte[]{1, 2, 3}, "image/jpeg"));

        AiInferenceClient aiClient = mock(AiInferenceClient.class);
        when(aiClient.inferDisease(any(), anyString())).thenAnswer(inv -> {
            Thread.sleep(60);
            return Map.of(
                    "status", "COMPLETED",
                    "predicted_class", "Tomato_healthy",
                    "predicted_class_id", "12",
                    "confidence_score", 0.94,
                    "model_name", "crop_disease_model",
                    "model_version", "test-v1"
            );
        });

        DiseaseAnalysisService service = new DiseaseAnalysisService(repo, images, auth, aiClient, null, null);
        ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor();
        service.setAnalysisTaskExecutor(exec);
        try {
            // Submit twice concurrently with same idempotency key
            CountDownLatch start = new CountDownLatch(1);
            Future<Map<String, Object>> f1 = exec.submit(() -> {
                start.await();
                return service.submit("farm-1", "f1", "img-1", "owner-1", "idem-key-1", true);
            });
            Future<Map<String, Object>> f2 = exec.submit(() -> {
                start.await();
                return service.submit("farm-1", "f1", "img-1", "owner-1", "idem-key-1", true);
            });
            start.countDown();
            Map<String, Object> r1 = f1.get(5, TimeUnit.SECONDS);
            Map<String, Object> r2 = f2.get(5, TimeUnit.SECONDS);
            assertEquals(r1.get("analysisId"), r2.get("analysisId"));

            // Wait for background execution to finish
            String analysisId = String.valueOf(r1.get("analysisId"));
            long deadline = System.currentTimeMillis() + 3000;
            String finalStatus = "PENDING";
            while (System.currentTimeMillis() < deadline) {
                Map<String, Object> current = service.get("farm-1", "farm-1--f1", analysisId, "owner-1");
                finalStatus = String.valueOf(current.get("status"));
                if ("COMPLETED".equals(finalStatus)) break;
                Thread.sleep(25);
            }
            assertEquals("COMPLETED", finalStatus);
            verify(aiClient, times(1)).inferDisease(any(), anyString());
        } finally {
            exec.shutdown();
        }
    }

    @Test
    void concurrentPaymentsCreateDistinctRecordsWithoutDuplicatesOrLostWrites() throws Exception {
        FirebaseConfig fb = mock(FirebaseConfig.class);
        when(fb.isInitialized()).thenReturn(false);
        when(fb.isConfigured()).thenReturn(false);
        MockEnvironment env = new MockEnvironment();

        FirestoreFarmRepository farmRepo = new FirestoreFarmRepository(fb, env);
        FarmMembershipRepository mbrRepo = new FarmMembershipRepository(fb, env);
        FirestoreFieldAssignmentRepository asgnRepo = new FirestoreFieldAssignmentRepository(fb, env);
        FirestoreUserRepository userRepo = new FirestoreUserRepository(fb, env);
        FirestorePaymentRepository payRepo = new FirestorePaymentRepository(fb);

        userRepo.initializeProfile("owner-p", "owner@agroai.org", new InitializeProfileRequest("Owner", null, null, "en"));
        userRepo.initializeProfile("farmer-p", "farmer@agroai.org", new InitializeProfileRequest("Farmer", null, null, "en"));
        Farm farm = new Farm("farm-pay-1", "Pay Farm", "owner-p", "uid_owner", "Dhaka", "Dhaka", 4.0, FarmVisibility.PRIVATE);
        farm.setStatus(FarmStatus.ACTIVE);
        farmRepo.save(farm);
        mbrRepo.saveMembership(new FarmMembership(
                KeyEncoder.membershipDocId("farm-pay-1", "owner-p"), "farm-pay-1", "owner-p", FarmRole.OWNER, MembershipStatus.ACTIVE));

        PaymentService paymentService = new PaymentService(payRepo, farmRepo, mbrRepo, asgnRepo, userRepo, fb);
        int threads = 8;
        ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        CountDownLatch start = new CountDownLatch(1);
        Set<String> paymentIds = ConcurrentHashMap.newKeySet();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                start.await();
                PaymentRecord rec = paymentService.recordPayment("farm-pay-1",
                        new RecordPaymentRequest(null, "farmer-p", BigDecimal.valueOf(100 + idx), "BDT",
                                Instant.now(), "Harvest work #" + idx, null),
                        "owner-p");
                paymentIds.add(rec.paymentId());
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) f.get(5, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(threads, paymentIds.size());
        assertEquals(threads, payRepo.findByFarmId("farm-pay-1", null, 50).size());
    }

    @Test
    void parallelGetLatestForFarmSkipsUnauthorizedFieldsAndIsolatesData() {
        FieldRepository fieldRepo = mock(FieldRepository.class);
        FieldMonitoringRepository monRepo = mock(FieldMonitoringRepository.class);
        MonitoringAuthorizationService auth = mock(MonitoringAuthorizationService.class);
        AiInferenceClient aiClient = mock(AiInferenceClient.class);

        com.agroai.model.Field f1 = new com.agroai.model.Field("farm-iso--a", "a", "farm-iso", "Allowed", 1.0);
        f1.setStatus(FieldStatus.ACTIVE);
        com.agroai.model.Field f2 = new com.agroai.model.Field("farm-iso--b", "b", "farm-iso", "Denied", 1.0);
        f2.setStatus(FieldStatus.ACTIVE);
        when(fieldRepo.findByFarmId("farm-iso")).thenReturn(List.of(f1, f2));
        when(auth.requireReadAccess("farm-iso", "farm-iso--a", "farmer-1")).thenReturn(f1);
        when(auth.requireReadAccess("farm-iso", "farm-iso--b", "farmer-1"))
                .thenThrow(new com.agroai.exception.UnauthorizedResourceAccessException("field", "farm-iso--b", "denied"));
        when(monRepo.page(eq("ai_analysis_results"), eq("farm-iso"), eq("farm-iso--a"), isNull(), anyInt(), anyMap(), isNull(), isNull()))
                .thenReturn(new CursorPage<>(List.of(Map.of("analysisId", "an-a", "farmId", "farm-iso", "fieldId", "farm-iso--a", "status", "COMPLETED")), null, false));

        AgriculturalAnalysisService service = new AgriculturalAnalysisService(
                monRepo, auth, aiClient, Executors.newVirtualThreadPerTaskExecutor(), fieldRepo);
        Map<String, Map<String, Object>> result = service.getLatestForFarm("farm-iso", "farmer-1");
        assertTrue(result.containsKey("farm-iso--a"));
        assertFalse(result.containsKey("farm-iso--b"));
        assertFalse(result.containsKey("b"));
    }

    @Test
    void aiAvailabilityUsesSingleFlightCoalescingUnderConcurrentRequests() throws Exception {
        AiInferenceClient client = new AiInferenceClient(
                new RestTemplateBuilder(), "http://localhost:8000", 5000, 5000, 10000, 15000, "test-key");
        java.lang.reflect.Field templateField = AiInferenceClient.class.getDeclaredField("availabilityTemplate");
        templateField.setAccessible(true);
        RestTemplate rt = (RestTemplate) templateField.get(client);
        MockRestServiceServer server = MockRestServiceServer.createServer(rt);
        AtomicInteger hits = new AtomicInteger();
        server.expect(org.springframework.test.web.client.ExpectedCount.once(),
                        org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("http://localhost:8000/api/v1/inference/availability"))
                .andRespond(req -> {
                    hits.incrementAndGet();
                    try { Thread.sleep(60); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    return org.springframework.test.web.client.response.MockRestResponseCreators
                            .withSuccess("{\"available\":true,\"status\":\"AVAILABLE\"}", MediaType.APPLICATION_JSON)
                            .createResponse(req);
                });

        int threads = 8;
        ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Map<String, Object>>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return client.availability();
            }));
        }
        start.countDown();
        for (Future<Map<String, Object>> f : futures) {
            assertEquals(Boolean.TRUE, f.get(5, TimeUnit.SECONDS).get("available"));
        }
        pool.shutdown();

        assertEquals(1, hits.get());
        assertEquals(1, client.getAvailabilityCacheMisses());
        assertEquals(threads - 1, client.getAvailabilityCacheHits());
        server.verify();
    }
}
