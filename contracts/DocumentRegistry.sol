// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

/**
 * @title DocumentRegistry
 * @notice Anchors SHA-256 hashes of BlockVerify-issued credential PDFs on Polygon Amoy.
 *         Privacy rule: only document hash, issuer address, timestamp, and revocation state go on-chain.
 */
contract DocumentRegistry {
    address public owner;

    mapping(address => bool) public authorized;

    struct Credential {
        address issuer;
        uint256 issuedAt;
        bool revoked;
        bool exists;
    }

    mapping(bytes32 => Credential) private credentials;

    event InstituteAuthorized(address indexed institute);
    event InstituteRemoved(address indexed institute);
    event CredentialIssued(bytes32 indexed docHash, address indexed issuer, uint256 issuedAt);
    event CredentialRevoked(bytes32 indexed docHash, address indexed issuer, uint256 revokedAt);

    modifier onlyOwner() {
        require(msg.sender == owner, "Only owner can perform this action");
        _;
    }

    modifier onlyAuthorized() {
        require(authorized[msg.sender], "Caller is not an authorized institute");
        _;
    }

    constructor() {
        owner = msg.sender;
    }

    function authorizeInstitute(address institute) external onlyOwner {
        require(institute != address(0), "Invalid institute address");
        require(!authorized[institute], "Institute already authorized");
        authorized[institute] = true;
        emit InstituteAuthorized(institute);
    }

    function removeInstitute(address institute) external onlyOwner {
        require(institute != address(0), "Invalid institute address");
        require(authorized[institute], "Institute not authorized");
        authorized[institute] = false;
        emit InstituteRemoved(institute);
    }

    function issueCredential(bytes32 docHash) external onlyAuthorized {
        require(docHash != bytes32(0), "Invalid document hash");
        require(!credentials[docHash].exists, "Credential hash already exists");

        credentials[docHash] = Credential({
            issuer: msg.sender,
            issuedAt: block.timestamp,
            revoked: false,
            exists: true
        });

        emit CredentialIssued(docHash, msg.sender, block.timestamp);
    }

    function revokeCredential(bytes32 docHash) external {
        Credential storage cred = credentials[docHash];
        require(cred.exists, "Credential does not exist");
        require(cred.issuer == msg.sender, "Only original issuer can revoke");
        require(!cred.revoked, "Credential already revoked");

        cred.revoked = true;
        emit CredentialRevoked(docHash, msg.sender, block.timestamp);
    }

    function verifyCredential(bytes32 docHash)
        external
        view
        returns (bool exists, bool revoked, address issuer, uint256 issuedAt)
    {
        Credential memory cred = credentials[docHash];
        return (cred.exists, cred.revoked, cred.issuer, cred.issuedAt);
    }
}
