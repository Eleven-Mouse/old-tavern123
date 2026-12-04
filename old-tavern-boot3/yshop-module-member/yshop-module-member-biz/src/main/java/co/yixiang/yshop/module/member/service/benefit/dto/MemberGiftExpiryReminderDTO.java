package co.yixiang.yshop.module.member.service.benefit.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 到期提醒只读快照，支持客户端错过实时消息后重新查询。 */
public record MemberGiftExpiryReminderDTO(Long id, Long memberId, BigDecimal amount, BigDecimal remainAmount,
                                          String reason, LocalDateTime expireTime, long days) {}
