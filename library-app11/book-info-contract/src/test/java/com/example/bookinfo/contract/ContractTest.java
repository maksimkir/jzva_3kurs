package com.example.bookinfo.contract;

import com.example.bookinfo.grpc.BookInfoGrpc;
import com.example.bookinfo.grpc.PriceReply;
import com.example.bookinfo.grpc.RatingReply;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Контракт: класи з book_info.proto згенеровано під час збірки, повідомлення серіалізуються без втрат. */
class ContractTest {

    @Test
    void protoMessages_roundTripThroughBinaryFormat() throws Exception {
        RatingReply reply = RatingReply.newBuilder().setIsbn("9780132350884").setAverage(4.7).setVotes(1520).build();

        RatingReply parsed = RatingReply.parseFrom(reply.toByteArray());

        assertThat(parsed).isEqualTo(reply);
        assertThat(PriceReply.newBuilder().setAmountMinor(34900).build().getAmountMinor()).isEqualTo(34900);
    }

    @Test
    void grpcService_hasThreeRpcMethods() {
        assertThat(BookInfoGrpc.getServiceDescriptor().getMethods())
                .extracting(m -> m.getBareMethodName())
                .containsExactlyInAnyOrder("GetRating", "GetAvailability", "GetPrice");
    }

    @Test
    void restDtos_areValueObjects() {
        assertThat(new PriceResponse("1", new BigDecimal("349.00"), "UAH"))
                .isEqualTo(new PriceResponse("1", new BigDecimal("349.00"), "UAH"));
        assertThat(new RatingResponse("1", 4.5, 10).votes()).isEqualTo(10);
        assertThat(new AvailabilityResponse("1", 2, 5).copies()).isEqualTo(5);
    }
}
