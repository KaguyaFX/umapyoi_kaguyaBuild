package net.tracen.umapyoi.registry.factors;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.umadata.UmaDataBasicStatus;
import net.tracen.umapyoi.utils.UmaSoulUtils;
import net.tracen.umapyoi.utils.UmaStatusUtils.StatusType;

public class StatusFactor extends UmaFactor {

	private final StatusType statusType;

	public StatusFactor(StatusType status) {
		super(FactorType.STATUS);
		this.statusType = status;
	}

	public StatusType getStatusType() {
		return statusType;
	}

	@Override
	public void applyFactor(ItemStack soul, UmaFactorStack stack) {
		int level = stack.getLevel();
		addStatus(soul, level, (level + 1) / 2);
	}

	public void addStatus(ItemStack soul, int capBonus, int statBonus) {
		int index = statusType.getId();
		int[] caps = UmaSoulUtils.getMaxProperty(soul).toArray();
		int[] stats = UmaSoulUtils.getProperty(soul).toArray();
		caps[index] = Math.min(UmaSoulUtils.MAX_PROPERTY, caps[index] + capBonus);
		stats[index] = Math.min(caps[index], stats[index] + statBonus);
		soul.set(DataComponentsTypeRegistry.UMADATA_MAX_BASIC_STATUS, UmaDataBasicStatus.init(caps));
		soul.set(DataComponentsTypeRegistry.UMADATA_BASIC_STATUS, UmaDataBasicStatus.init(stats));
	}

	@Override
	public Component getDescription(UmaFactorStack stack) {
		return this.getFullDescription(stack.getLevel());
	}

}
