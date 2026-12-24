package com.gonggugonggu.address.service;

import com.gonggugonggu.address.domain.MemberAddress;
import com.gonggugonggu.address.dto.AddressRequest;
import com.gonggugonggu.address.dto.AddressResponse;
import com.gonggugonggu.address.dto.AddressUpdateRequest;
import com.gonggugonggu.address.exception.AddressNotFoundException;
import com.gonggugonggu.address.repository.MemberAddressRepository;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AddressService {
    private final MemberAddressRepository addresses;
    private final MemberRepository members;

    public AddressService(MemberAddressRepository addresses, MemberRepository members) {
        this.addresses = addresses;
        this.members = members;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(String email) {
        return addresses.findAllByMemberEmailOrderByIdAsc(email).stream().map(AddressResponse::from).toList();
    }

    @Transactional
    public AddressResponse create(String email, AddressRequest request) {
        Member member = memberWithLock(email);
        List<MemberAddress> owned = addresses.findAllByMemberIdOrderByIdAsc(member.getId());
        boolean makeDefault = request.isDefault() || owned.isEmpty();
        if (makeDefault) owned.forEach(MemberAddress::clearDefault);
        MemberAddress address = addresses.saveAndFlush(MemberAddress.create(member,
                request.recipientName(), request.phone(), request.postalCode(),
                request.addressLine1(), request.addressLine2(), makeDefault));
        return AddressResponse.from(address);
    }

    @Transactional
    public AddressResponse update(String email, Long id, AddressUpdateRequest request) {
        Member member = memberWithLock(email);
        List<MemberAddress> owned = addresses.findAllByMemberIdOrderByIdAsc(member.getId());
        MemberAddress target = owned.stream().filter(address -> address.getId().equals(id))
                .findFirst().orElseThrow(AddressNotFoundException::new);
        target.update(request.recipientName(), request.phone(), request.postalCode(),
                request.addressLine1(), request.addressLine2());
        if (Boolean.TRUE.equals(request.isDefault())) {
            owned.forEach(MemberAddress::clearDefault);
            target.selectAsDefault();
        }
        addresses.flush();
        return AddressResponse.from(target);
    }

    @Transactional
    public void delete(String email, Long id) {
        Member member = memberWithLock(email);
        List<MemberAddress> owned = addresses.findAllByMemberIdOrderByIdAsc(member.getId());
        MemberAddress target = owned.stream().filter(address -> address.getId().equals(id))
                .findFirst().orElseThrow(AddressNotFoundException::new);
        addresses.delete(target);
        if (target.isDefaultAddress()) {
            owned.stream().filter(address -> !address.getId().equals(id)).findFirst()
                    .ifPresent(MemberAddress::selectAsDefault);
        }
    }

    private Member memberWithLock(String email) {
        return members.findWithLockByEmail(email).orElseThrow(AddressNotFoundException::new);
    }
}
