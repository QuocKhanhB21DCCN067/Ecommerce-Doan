package com.thucpham.controller;

import java.util.Date;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody; 
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.thucpham.dto.CartRequest;
import com.thucpham.entity.Cart;
import com.thucpham.entity.CartDetail;
import com.thucpham.entity.Order;
import com.thucpham.entity.OrderDetail;
import com.thucpham.entity.Product;
import com.thucpham.repository.CartDetailRepository;
import com.thucpham.repository.CartRepository;
import com.thucpham.repository.OrderDetailRepository;
import com.thucpham.repository.OrderRepository;
import com.thucpham.repository.ProductRepository;
import com.thucpham.repository.UserRepository;
import com.thucpham.utils.SendMailUtil;

@CrossOrigin("*")
@RestController
@RequestMapping("api/orders")
public class OrderApi {

	@Autowired
	OrderRepository orderRepository; 

	@Autowired
	OrderDetailRepository orderDetailRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	CartRepository cartRepository;

	@Autowired
	CartDetailRepository cartDetailRepository;

	@Autowired
	ProductRepository productRepository;

	@Autowired
	SendMailUtil senMail;

	// lấy tất cả đơn hàng
	@GetMapping 
	public ResponseEntity<List<Order>> findAll() { 
		return ResponseEntity.ok(orderRepository.findAllByOrderByOrdersIdDesc()); 
	}

	// lấy đơn hàng theo id
	@GetMapping("{id}")
	public ResponseEntity<Order> getById(@PathVariable("id") Long id) { 
		if (!orderRepository.existsById(id)) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.ok(orderRepository.findById(id).get());
	}

	// Lấy đơn hàng theo email người dùng
	@GetMapping("/user/{email}")
	public ResponseEntity<List<Order>> getByUser(@PathVariable("email") String email) {  
		if (!userRepository.existsByEmail(email)) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity
				.ok(orderRepository.findByUserOrderByOrdersIdDesc(userRepository.findByEmail(email).get()));
	}

	// Lấy đơn hàng theo trạng thái, id, cập nhật trạng thái đơn hàng
	@GetMapping("updateStatus/{id}/{status}")
	public ResponseEntity<Void> updateStatus(@PathVariable("id") Long id, @PathVariable("status") int status) {
		if (!orderRepository.existsById(id)) {
			return ResponseEntity.notFound().build();
		}
		Order order = orderRepository.findById(id).get();
		order.setStatus(status);
		if(status == 2) updateProduct(order);
		orderRepository.save(order);

		// Gửi mail thông báo tùy theo trạng thái
		if (status == 3 || status == 6)
			senMail.sendMailOrderCancel(order);
		if (status == 1)
			senMail.sendMailOrderDeliver(order);
		if (status == 2)
			senMail.sendMailOrderSuccess(order);

		return ResponseEntity.ok().build();
	}

	// Thanh toán đơn hàng bằng COD
	@PostMapping("/{email}")
	public ResponseEntity<Order> checkout(@PathVariable("email") String email, @RequestBody CartRequest cartRequest) {
		// lấy mặt hàng trong giỏ hàng
		Cart cart = cartRepository.findById(cartRequest.getCartId()).get();

		if (!userRepository.existsByEmail(email)) {
			return ResponseEntity.notFound().build();
		}
		if (!cartRepository.existsById(cart.getCartId())) {
			return ResponseEntity.notFound().build();
		}
		// lấy danh sách chi tiết giỏ hàng
		List<CartDetail> items = cartDetailRepository.findByCart(cart);

		// tính trọng lượng đơn hàng
		Double weight = 0.0;
		for (CartDetail i : items) {
			weight += i.getProduct().getWeight() * i.getQuantity();
		}

		// tạo đơn hàng mới
		Order order = orderRepository.save(new Order(0L, new Date(), cartRequest.getAmount(), cart.getAddress(),
				cart.getPhone(), cartRequest.getShippingFee(), weight, 0,
				userRepository.findByEmail(email).get()));

		// lưu chi tiết đơn hàng
		for (CartDetail i : items) {
			OrderDetail orderDetail = new OrderDetail(0L, i.getQuantity(), i.getProduct().getPrice(), i.getProduct(), order);
			orderDetailRepository.save(orderDetail);
		}
		// xóa giỏ hàng sau khi đặt hàng
		for (CartDetail i : items) {
			cartDetailRepository.delete(i);
		}
		senMail.sendMailOrder(order);
		return ResponseEntity.ok(order);
	}

	// Hủy đơn hàng
	@GetMapping("cancel/{orderId}")
	public ResponseEntity<Void> cancel(@PathVariable("orderId") Long id) {
		if (!orderRepository.existsById(id)) {
			return ResponseEntity.notFound().build();
		}
		Order order = orderRepository.findById(id).get();
		order.setStatus(3);
		orderRepository.save(order);
		senMail.sendMailOrderCancel(order);
		return ResponseEntity.ok().build();
	}

	// Cập nhật đơn hàng đang giao
	@GetMapping("deliver/{orderId}")
	public ResponseEntity<Void> deliver(@PathVariable("orderId") Long id) {
		if (!orderRepository.existsById(id)) {
			return ResponseEntity.notFound().build();
		}
		Order order = orderRepository.findById(id).get();
		order.setStatus(1);
		orderRepository.save(order);
		senMail.sendMailOrderDeliver(order);
		return ResponseEntity.ok().build();
	}

	// Xác nhận đơn hàng thành công
	@GetMapping("success/{orderId}")
	public ResponseEntity<Void> success(@PathVariable("orderId") Long id) {
			Order order = orderRepository.findById(id).get();
			order.setStatus(2);
			orderRepository.save(order);
			updateProduct(order); // Cập nhật kho khi thành công
			senMail.sendMailOrderSuccess(order);
			return ResponseEntity.ok().build();
	}

	// cập nhật hàng tồn kho
	public void updateProduct(Order order) {
		System.out.println("order" + order);
		List<OrderDetail> listOrderDetail = orderDetailRepository.findByOrder(order);
		for (OrderDetail orderDetail : listOrderDetail) {
			Product product = productRepository.findById(orderDetail.getProduct().getProductId()).get();
			System.out.println("Product: " + product);
			if (product != null) {
				product.setQuantity(product.getQuantity() - orderDetail.getQuantity());
				product.setSold(product.getSold() + orderDetail.getQuantity());
				productRepository.save(product);
			}
		}
	}

}
