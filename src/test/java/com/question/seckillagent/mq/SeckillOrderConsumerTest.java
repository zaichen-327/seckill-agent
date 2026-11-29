package com.question.seckillagent.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.service.OrderService;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SeckillOrderConsumerTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final OrderService orderService = mock(OrderService.class);
    private final Channel channel = mock(Channel.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SeckillOrderConsumer consumer = new SeckillOrderConsumer(redis, objectMapper, orderService);

    @Test
    void redeliveredSameMessageDoesNotRefillRedis() throws Exception {
        SeckillOrder existing = new SeckillOrder();
        existing.setId(10L);
        existing.setMessageId("m1");
        when(orderService.createPendingOrder(1L, 2L, "m1"))
                .thenThrow(new DuplicateKeyException("duplicate"));
        when(orderService.findOrder(1L, 2L)).thenReturn(existing);

        consumer.onMessage(message("m1"), channel);

        verifyNoInteractions(redis);
        verify(channel).basicAck(anyLong(), anyBoolean());
    }

    @Test
    void differentMessageForSameUserRefillsRedis() throws Exception {
        SeckillOrder existing = new SeckillOrder();
        existing.setId(10L);
        existing.setMessageId("m-old");
        when(orderService.createPendingOrder(1L, 2L, "m-new"))
                .thenThrow(new DuplicateKeyException("duplicate"));
        when(orderService.findOrder(1L, 2L)).thenReturn(existing);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);

        consumer.onMessage(message("m-new"), channel);

        verify(valueOps).increment("seckill:stock:1");
        verify(channel).basicAck(anyLong(), anyBoolean());
    }

    private Message message(String messageId) throws Exception {
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(1L);
        return new Message(objectMapper.writeValueAsBytes(new SeckillMessage(1L, 2L, messageId)), properties);
    }
}
