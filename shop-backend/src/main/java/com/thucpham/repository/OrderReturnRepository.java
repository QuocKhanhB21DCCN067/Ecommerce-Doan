package com.thucpham.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.thucpham.entity.Order;
import com.thucpham.entity.OrderReturn;

@Repository
public interface OrderReturnRepository extends JpaRepository<OrderReturn, Long> {

  OrderReturn findByOrder(Order order);

}
