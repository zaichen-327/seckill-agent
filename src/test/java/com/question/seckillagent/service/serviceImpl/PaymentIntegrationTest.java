package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.domain.order.OrderStatus;
import com.question.seckillagent.domain.payment.PaymentStatus;
import com.question.seckillagent.entity.AuditLog;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.InventoryLedger;
import com.question.seckillagent.entity.PaymentRecord;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.mapper.AuditLogMapper;
import com.question.seckillagent.mapper.InventoryLedgerMapper;
import com.question.seckillagent.mapper.PaymentRecordMapper;
import com.question.seckillagent.mapper.SeckillOrderMapper;
import com.question.seckillagent.service.InventoryService;
import com.question.seckillagent.service.OrderService;
import com.question.seckillagent.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
class PaymentIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private SeckillOrderMapper seckillOrderMapper;

    @Autowired
    private PaymentRecordMapper paymentRecordMapper;

    @Autowired
    private InventoryLedgerMapper inventoryLedgerMapper;

    @Autowired
    private AuditLogMapper auditLogMapper;

    @Test
    void successCallbackIsIdempotentAndConfirmsInventory() {
        long userId = System.nanoTime();
        InventoryAccount before = inventoryService.getAccount(1L);

        SeckillOrder order = orderService.createPendingOrder(1L, userId, UUID.randomUUID().toString());
        String paymentNo = paymentService.createPayment(order.getId(), userId);

        paymentService.handleCallback(paymentNo, true);

        SeckillOrder paid = seckillOrderMapper.selectById(order.getId());
        assertEquals(OrderStatus.PAID, paid.getStatus());

        PaymentRecord payment = paymentRecordMapper.selectOne(new QueryWrapper<PaymentRecord>()
                .eq("payment_no", paymentNo));
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());

        InventoryAccount after = inventoryService.getAccount(1L);
        assertEquals(before.getAvailable() - 1, after.getAvailable());
        assertEquals(before.getReserved(), after.getReserved());
        assertEquals(before.getSold() + 1, after.getSold());

        Long confirmCount = inventoryLedgerMapper.selectCount(new QueryWrapper<InventoryLedger>()
                .eq("idempotency_key", "ORDER_CONFIRM:" + order.getId()));
        assertEquals(1L, confirmCount);

        Long orderAuditCount = auditLogMapper.selectCount(new QueryWrapper<AuditLog>()
                .eq("target_type", "ORDER")
                .eq("target_id", order.getId()));
        assertEquals(2L, orderAuditCount);

        paymentService.handleCallback(paymentNo, true);

        assertEquals(1L, inventoryLedgerMapper.selectCount(new QueryWrapper<InventoryLedger>()
                .eq("idempotency_key", "ORDER_CONFIRM:" + order.getId())));
        assertEquals(2L, auditLogMapper.selectCount(new QueryWrapper<AuditLog>()
                .eq("target_type", "ORDER")
                .eq("target_id", order.getId())));
    }
}
