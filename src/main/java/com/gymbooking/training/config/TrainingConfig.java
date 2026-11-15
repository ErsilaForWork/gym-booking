package com.gymbooking.training.config;

import com.gymbooking.training.mapper.BookingMapper;
import com.gymbooking.training.mapper.FeedbackMapper;
import com.gymbooking.training.mapper.TrainingMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TrainingConfig {
    @Bean
    TrainingMapper trainingMapper() {
        return new TrainingMapper();
    }

    @Bean
    BookingMapper bookingMapper(TrainingMapper trainingMapper) {
        return new BookingMapper(trainingMapper);
    }

    @Bean
    FeedbackMapper feedbackMapper() {
        return new FeedbackMapper();
    }
}
