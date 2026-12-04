-- 存酒多图增量，仅新增关联表；既有单图记录仍保存在主表中。
CREATE TABLE IF NOT EXISTS `yshop_bottle_storage_photo` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `storage_id` bigint NOT NULL COMMENT '存酒记录',
  `position` int NOT NULL COMMENT '图片顺序，从零开始',
  `photo` varchar(512) NOT NULL COMMENT '已上传图片的地址',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bottle_photo_position` (`storage_id`, `position`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='存酒照片关联';
