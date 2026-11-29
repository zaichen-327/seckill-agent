package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.question.seckillagent.domain.inventory.InventoryEventType;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.InventoryLedger;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.exception.BusinessException;
import com.question.seckillagent.mapper.InventoryAccountMapper;
import com.question.seckillagent.mapper.InventoryLedgerMapper;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.service.InventoryService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryServiceImpl implements InventoryService {

    private static final int QUANTITY_ONE = 1;

    private final InventoryAccountMapper inventoryAccountMapper;
    private final InventoryLedgerMapper inventoryLedgerMapper;
    private final SeckillActivityMapper seckillActivityMapper;

    public InventoryServiceImpl(InventoryAccountMapper inventoryAccountMapper,
                                InventoryLedgerMapper inventoryLedgerMapper,
                                SeckillActivityMapper seckillActivityMapper) {
        this.inventoryAccountMapper = inventoryAccountMapper;
        this.inventoryLedgerMapper = inventoryLedgerMapper;
        this.seckillActivityMapper = seckillActivityMapper;
    }

    @Override
    @Transactional
    public void initializeAccount(Long activityId) {
        if (getAccount(activityId) != null) {
            return;
        }
        SeckillActivity activity = seckillActivityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }

        InventoryAccount account = new InventoryAccount();
        account.setActivityId(activityId);
        int total = Math.max(activity.getInitialStock(), 0);
        int available = Math.min(Math.max(activity.getAvailableStock(), 0), total);
        account.setTotal(total);
        account.setAvailable(available);
        account.setReserved(0);
        account.setSold(total - available);
        try {
            inventoryAccountMapper.insert(account);
        } catch (DuplicateKeyException ignored) {
            // 并发初始化时另一个请求已经插入，保持幂等
        }
    }

    @Override
    @Transactional
    public boolean reserve(Long activityId, Long orderId) {
        return applyEvent(activityId, orderId, InventoryEventType.RESERVE,
                "available = available - 1, reserved = reserved + 1", "available");
    }

    @Override
    @Transactional
    public boolean confirm(Long activityId, Long orderId) {
        return applyEvent(activityId, orderId, InventoryEventType.CONFIRM,
                "reserved = reserved - 1, sold = sold + 1", "reserved");
    }

    @Override
    @Transactional
    public boolean release(Long activityId, Long orderId) {
        return applyEvent(activityId, orderId, InventoryEventType.RELEASE,
                "reserved = reserved - 1, available = available + 1", "reserved");
    }

    @Override
    public InventoryAccount getAccount(Long activityId) {
        return inventoryAccountMapper.selectOne(new QueryWrapper<InventoryAccount>()
                .eq("activity_id", activityId));
    }

    private boolean applyEvent(Long activityId,
                               Long orderId,
                               InventoryEventType type,
                               String setSql,
                               String guardColumn) {
        if (activityId == null || orderId == null) {
            throw new BusinessException("活动和订单不能为空");
        }
        String idempotencyKey = "ORDER_" + type.name() + ":" + orderId;
        Long existing = inventoryLedgerMapper.selectCount(new QueryWrapper<InventoryLedger>()
                .eq("idempotency_key", idempotencyKey));
        if (existing != null && existing > 0) {
            return false;
        }

        int affected = inventoryAccountMapper.update(null, new UpdateWrapper<InventoryAccount>()
                .eq("activity_id", activityId)
                .ge(guardColumn, QUANTITY_ONE)
                .setSql(setSql));
        if (affected == 0) {
            throw new BusinessException("库存不足或台账状态不允许该操作");
        }

        InventoryLedger ledger = new InventoryLedger();
        ledger.setActivityId(activityId);
        ledger.setOrderId(orderId);
        ledger.setType(type);
        ledger.setQuantity(QUANTITY_ONE);
        ledger.setIdempotencyKey(idempotencyKey);
        inventoryLedgerMapper.insert(ledger);
        return true;
    }
}
