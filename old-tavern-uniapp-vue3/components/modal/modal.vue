<template>
	<view @touchmove.stop.prevent>
		<view class="modal-box" :style="{width:props.width,padding:props.padding,borderRadius:props.radius}" :class="[(fadein || props.show)?'modal-normal':'modal-scale',props.show?'modal-show':'']">
			<view v-if="props.custom">
				<slot></slot>
			</view>
			<view v-else>
				<view class="modal-title" v-if="props.title">{{props.title}}</view>
				<view class="modal-content" :class="[props.title?'':'mtop']" :style="{color:props.color,fontSize:props.size+'rpx'}">
					<slot></slot>
				</view>
				<view class="modalBtn-box" :class="[props.button.length!=2?'flex-column':'']">
					<block v-for="(item,index) in props.button" :key="index">
						<button class="modal-btn" 
								:class="[
										''+(item.type || 'primary')+(item.plain?'-outline':''),
										props.button.length!=2?'btn-width':'',
										props.button.length>2?'mbtm':'',
										props.shape=='circle'?'circle-btn':'',
										'btn-' + (item.size || 'default'),										
									]"
								:hover-class="''+(item.plain?'outline':(item.type || 'primary'))+'-hover'" :data-index="index" @tap="handleClick">{{item.text || "确定"}}</button>
					</block>
				</view>
			</view>
		</view>
		<view class="modal-mask" :class="[props.show?'mask-show':'']" @tap="handleClickCancel"></view>
	</view>
</template>

<script setup>
import { ref } from 'vue'
//const props = defineProps(['show','custom','width','padding','radius','title','content','color','size','shape','button','maskClosable','fadein'])
const props = defineProps ({
	 show: {type: Boolean,default: false},
	 custom: {type: Boolean,default: false},
	 width: {type: String,default: "84%"},
	 padding: {type: String,default: "40rpx"},
	 radius: {type: String,default: "24rpx"},
	 title: {type: String,default: ""},
	 content: {type: String,default: ""},
	 color: {type: String,default: "#8A8A93"},
	 size: {type: Number,default: 28},
	 shape: {type: String,default: 'square'}, //形状 circle, square
	 button: {type: Array,
				default: function() {
					return [{
						text: "取消",
						type: "red",
						plain: true //是否空心
					}, {
						text: "确定",
						type: "red",
						plain: false
					}]
			}},
	maskClosable: {type: Boolean,default: true},
	custom: {type: Boolean,default: false},
	fadein: {type: Boolean,default: false} //淡入效果，自定义弹框插入input输入框时传true
})

// const show = ref(props.show)
// const maskClosable = ref(props.maskClosable)
const emit = defineEmits(['click','cancel','test'])
const handleClick = (e) => {
	if (!props.show) return;
	const dataset = e.currentTarget.dataset;
	emit('click', {
		index: Number(dataset.index)
	});
}
const handleClickCancel = () => {
	if (!props.maskClosable) return;
	emit('cancel');
}



	
</script>

<style lang="scss">
	.modal-box {
		position: fixed;
		left: 50%;
		top: 50%;
		margin: auto;
		background: $bg-color;
		z-index: 201;
		transition: all 0.3s ease-in-out;
		opacity: 0;
		box-sizing: border-box;
		visibility: hidden;
	}

	.modal-scale {
		transform: translate(-50%, -50%) scale(0);
	}

	.modal-normal {
		transform: translate(-50%, -50%) scale(1);
	}

	.modal-show {
		opacity: 1;
		visibility: visible;
	}

	.modal-mask {
		position: fixed;
		top: 0;
		left: 0;
		right: 0;
		bottom: 0;
		background: rgba(0, 0, 0, 0.6);
		z-index: 98;
		transition: all 0.3s ease-in-out;
		opacity: 0;
		visibility: hidden;
	}

	.mask-show {
		visibility: visible;
		opacity: 1;
	}

	.modal-title {
		text-align: center;
		font-size: 34rpx;
		color: $text-color-base;
		padding-top: 20rpx;
		font-weight: bold;
	}

	.modal-content {
		color: $text-color-assist;
		font-size: 28rpx;
		padding-top: 20rpx;
		padding-bottom: 60rpx;
	}

	.mtop {
		margin-top: 30rpx;
	}

	.mbtm {
		margin-bottom: 30rpx;
	}

	.modalBtn-box {
		width: 100%;
		display: flex;
		align-items: center;
		justify-content: space-between
	}

	.flex-column {
		flex-direction: column;
	}

	.modal-btn {
		width: 46%;
		height: 68rpx;
		line-height: 68rpx;
		position: relative;
		border-radius: 60rpx;
		font-size: 28rpx;
		overflow: visible;
		margin-left: 0;
		margin-right: 0;
		
		&.btn-default {
			font-size: 28rpx;
		}
		
		&.btn-lg {
			font-size: 32rpx;
		}
		
		&.btn-sm {
			font-size: 24rpx;
		}
	}

	.modal-btn::after {
		content: "";
		position: absolute;
		width: 200%;
		height: 200%;
		-webkit-transform-origin: 0 0;
		transform-origin: 0 0;
		-webkit-transform: scale(0.5, 0.5);
		transform: scale(0.5, 0.5);
		left: 0;
		top: 0;
		border-radius: 60rpx;
	}

	.btn-width {
		width: 80% !important;
	}

	.primary {
		background: $color-primary;
		color: $color-on-primary;
	}

	.primary-hover {
		background: $color-primary-deep;
		color: $color-on-primary;
	}

	.primary-outline {
		color: $color-primary;
		background: none;
	}

	.primary-outline::after {
		border: 1px solid $color-primary;
	}

	.danger {
		background: $color-error;
		color: $color-on-primary;
	}

	.danger-hover {
		background: $uv-error-dark;
		color: $color-on-primary;
	}

	.danger-outline {
		color: $color-error;
		background: none;
	}

	.danger-outline::after {
		border: 1px solid $color-error;
	}

	.red {
		background: $color-error;
		color: $color-on-primary;
	}

	.red-hover {
		background: $uv-error-dark;
		color: $color-on-primary;
	}

	.red-outline {
		color: $color-error;
		background: none;
	}

	.red-outline::after {
		border: 1px solid $color-error;
	}

	.warning {
		background: $color-warning;
		color: $color-on-primary;
	}

	.warning-hover {
		background: $uv-warning-dark;
		color: $color-on-primary;
	}

	.warning-outline {
		color: $color-warning;
		background: none;
	}

	.warning-outline::after {
		border: 1px solid $color-warning;
	}

	.green {
		background: $color-success;
		color: $color-on-primary;
	}

	.green-hover {
		background: $uv-success-dark;
		color: $color-on-primary;
	}

	.green-outline {
		color: $color-success;
		background: none;
	}

	.green-outline::after {
		border: 1px solid $color-success;
	}

	.white {
		background: $bg-color;
		color: $text-color-base;
	}

	.white-hover {
		background: $bg-color-primary;
		color: $text-color-assist;
	}

	.white-outline {
		color: $text-color-base;
		background: none;
	}

	.white-outline::after {
		border: 1px solid $border-color-strong;
	}

	.gray {
		background: $bg-color-grey;
		color: $text-color-assist;
	}

	.gray-hover {
		background: $bg-color-primary;
		color: $text-color-assist;
	}

	.gray-outline {
		color: $text-color-assist;
		background: none;
	}

	.gray-outline::after {
		border: 1px solid $border-color-strong;
	}

	.outline-hover {
		opacity: 0.6;
	}

	.circle-btn {
		border-radius: 40rpx !important;
	}

	.circle-btn::after {
		border-radius: 80rpx !important;
	}
</style>
