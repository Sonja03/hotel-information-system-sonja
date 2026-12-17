package org.unibl.etf.blueStars.models.responses;

import org.unibl.etf.blueStars.models.enums.BoardType;
import org.unibl.etf.blueStars.models.enums.DiscountType;
import org.unibl.etf.blueStars.models.enums.PricingUnit;

import java.math.BigDecimal;

/** Catalogue items as the manager sees them, inactive ones included. */
public final class CatalogItems {
    private CatalogItems() {
    }

    public record RatePlan(Integer ratePlanId, String name, BoardType boardType, BigDecimal boardSupplementPerNight,
                           Integer cancellationPolicyId, String cancellationPolicyName, boolean active) {
        public static RatePlan from(org.unibl.etf.blueStars.models.entities.RatePlan plan) {
            var policy = plan.getCancellationPolicy();
            return new RatePlan(plan.getRatePlanId(), plan.getName(), plan.getBoardType(),
                    plan.getBoardSupplementPerNight(), policy == null ? null : policy.getCancellationPolicyId(),
                    policy == null ? null : policy.getName(), plan.isActive());
        }
    }

    public record StayPackage(Integer stayPackageId, String name, String description, BigDecimal price, boolean active) {
        public static StayPackage from(org.unibl.etf.blueStars.models.entities.StayPackage item) {
            return new StayPackage(item.getStayPackageId(), item.getName(), item.getDescription(), item.getPrice(),
                    item.isActive());
        }
    }

    public record ExtraService(Integer extraServiceId, String name, String description, BigDecimal price,
                               PricingUnit pricingUnit, boolean active) {
        public static ExtraService from(org.unibl.etf.blueStars.models.entities.ExtraService item) {
            return new ExtraService(item.getExtraServiceId(), item.getName(), item.getDescription(), item.getPrice(),
                    item.getPricingUnit(), item.isActive());
        }
    }

    public record Promotion(Integer promotionId, String code, DiscountType discountType, BigDecimal value,
                            boolean active) {
        public static Promotion from(org.unibl.etf.blueStars.models.entities.Promotion item) {
            return new Promotion(item.getPromotionId(), item.getCode(), item.getDiscountType(), item.getValue(),
                    item.isActive());
        }
    }

    /** @param redeemedReservationId the reservation that used the voucher; a used voucher keeps its amount */
    public record Voucher(Integer voucherId, String code, BigDecimal amount, boolean active,
                          Integer redeemedReservationId) {
        public static Voucher from(org.unibl.etf.blueStars.models.entities.Voucher item) {
            return new Voucher(item.getVoucherId(), item.getCode(), item.getAmount(), item.isActive(),
                    item.getRedeemedReservation() == null ? null : item.getRedeemedReservation().getReservationId());
        }
    }
}
