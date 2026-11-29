package com.blockverify.blockchain;

import io.reactivex.Flowable;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Bool;
import org.web3j.abi.datatypes.Event;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.RemoteCall;
import org.web3j.protocol.core.RemoteFunctionCall;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.BaseEventResponse;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tuples.generated.Tuple4;
import org.web3j.tx.Contract;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;

/**
 * <p>Auto generated code.
 * <p><strong>Do not modify!</strong>
 * <p>Please use the <a href="https://docs.web3j.io/command_line.html">web3j command line tools</a>,
 * or the org.web3j.codegen.SolidityFunctionWrapperGenerator in the 
 * <a href="https://github.com/LFDT-web3j/web3j/tree/main/codegen">codegen module</a> to update.
 *
 * <p>Generated with web3j version 4.14.0.
 */
@SuppressWarnings("rawtypes")
public class DocumentRegistry extends Contract {
    public static final String BINARY = "6080604052348015600e575f80fd5b505f80546001600160a01b0319163317905561081b8061002d5f395ff3fe608060405234801561000f575f80fd5b506004361061007a575f3560e01c8063b918161111610058578063b91816111461015e578063ca6eec7814610190578063ec0619d4146101a3578063f41abb28146101b6575f80fd5b80634dbf87cc1461007e57806362594b241461011f5780638da5cb5b14610134575b5f80fd5b6100e561008c36600461075f565b5f90815260026020818152604092839020835160808101855281546001600160a01b03168082526001830154938201849052919093015460ff808216151595850186905261010090910416151560609093018390529193565b6040516101169493929190931515845291151560208401526001600160a01b03166040830152606082015260800190565b60405180910390f35b61013261012d366004610776565b6101c9565b005b5f54610146906001600160a01b031681565b6040516001600160a01b039091168152602001610116565b61018061016c366004610776565b60016020525f908152604090205460ff1681565b6040519015158152602001610116565b61013261019e36600461075f565b610303565b6101326101b136600461075f565b61046a565b6101326101c4366004610776565b610635565b5f546001600160a01b031633146101fb5760405162461bcd60e51b81526004016101f2906107a3565b60405180910390fd5b6001600160a01b03811661024d5760405162461bcd60e51b8152602060048201526019602482015278496e76616c696420696e73746974757465206164647265737360381b60448201526064016101f2565b6001600160a01b0381165f9081526001602052604090205460ff16156102b55760405162461bcd60e51b815260206004820152601c60248201527f496e7374697475746520616c726561647920617574686f72697a65640000000060448201526064016101f2565b6001600160a01b0381165f818152600160208190526040808320805460ff1916909217909155517fa3ac0e52997e8026f67418b4ee52b35f273caecd9f0e37e7908b20a8fe23c3419190a250565b5f81815260026020819052604090912090810154610100900460ff1661036b5760405162461bcd60e51b815260206004820152601960248201527f43726564656e7469616c20646f6573206e6f742065786973740000000000000060448201526064016101f2565b80546001600160a01b031633146103c45760405162461bcd60e51b815260206004820152601f60248201527f4f6e6c79206f726967696e616c206973737565722063616e207265766f6b650060448201526064016101f2565b600281015460ff16156104195760405162461bcd60e51b815260206004820152601a60248201527f43726564656e7469616c20616c7265616479207265766f6b656400000000000060448201526064016101f2565b60028101805460ff19166001179055604051339083907f80d4746828447d65eceb938c7f9d85fbeb232fe7819d5209ed452b3940f8904b9061045e9042815260200190565b60405180910390a35050565b335f9081526001602052604090205460ff166104d65760405162461bcd60e51b815260206004820152602560248201527f43616c6c6572206973206e6f7420616e20617574686f72697a656420696e7374604482015264697475746560d81b60648201526084016101f2565b8061051b5760405162461bcd60e51b8152602060048201526015602482015274092dcecc2d8d2c840c8dec6eadacadce840d0c2e6d605b1b60448201526064016101f2565b5f8181526002602081905260409091200154610100900460ff16156105825760405162461bcd60e51b815260206004820152601e60248201527f43726564656e7469616c206861736820616c726561647920657869737473000060448201526064016101f2565b60408051608081018252338082524260208084018281525f8587018181526001606088018181528a84526002808752938a9020985189546001600160a01b0319166001600160a01b039091161789559351908801555195018054915161ffff1990921695151561ff00191695909517610100911515919091021790935592519283529183917f9b60e47e0de9dd13e3abeaa344b9315385a37fc57bf220201f068e387f16d8a4910160405180910390a350565b5f546001600160a01b0316331461065e5760405162461bcd60e51b81526004016101f2906107a3565b6001600160a01b0381166106b05760405162461bcd60e51b8152602060048201526019602482015278496e76616c696420696e73746974757465206164647265737360381b60448201526064016101f2565b6001600160a01b0381165f9081526001602052604090205460ff166107175760405162461bcd60e51b815260206004820152601860248201527f496e73746974757465206e6f7420617574686f72697a6564000000000000000060448201526064016101f2565b6001600160a01b0381165f81815260016020526040808220805460ff19169055517f6d6bb83ff3e7da8b0674e2c94466a5420628dd98fad5650c9243c4adb16401dc9190a250565b5f6020828403121561076f575f80fd5b5035919050565b5f60208284031215610786575f80fd5b81356001600160a01b038116811461079c575f80fd5b9392505050565b60208082526022908201527f4f6e6c79206f776e65722063616e20706572666f726d2074686973206163746960408201526137b760f11b60608201526080019056fea2646970667358221220789c2621957cd4df0c83a4e69d230d7aac15409bbee7bc62f29d4c9964f9f7b664736f6c634300081a0033";

    private static String librariesLinkedBinary;

    public static final String FUNC_AUTHORIZEINSTITUTE = "authorizeInstitute";

    public static final String FUNC_AUTHORIZED = "authorized";

    public static final String FUNC_ISSUECREDENTIAL = "issueCredential";

    public static final String FUNC_OWNER = "owner";

    public static final String FUNC_REMOVEINSTITUTE = "removeInstitute";

    public static final String FUNC_REVOKECREDENTIAL = "revokeCredential";

    public static final String FUNC_VERIFYCREDENTIAL = "verifyCredential";

    public static final Event CREDENTIALISSUED_EVENT = new Event("CredentialIssued", 
            Arrays.<TypeReference<?>>asList(new TypeReference<Bytes32>(true) {}, new TypeReference<Address>(true) {}, new TypeReference<Uint256>() {}));
    ;

    public static final Event CREDENTIALREVOKED_EVENT = new Event("CredentialRevoked", 
            Arrays.<TypeReference<?>>asList(new TypeReference<Bytes32>(true) {}, new TypeReference<Address>(true) {}, new TypeReference<Uint256>() {}));
    ;

    public static final Event INSTITUTEAUTHORIZED_EVENT = new Event("InstituteAuthorized", 
            Arrays.<TypeReference<?>>asList(new TypeReference<Address>(true) {}));
    ;

    public static final Event INSTITUTEREMOVED_EVENT = new Event("InstituteRemoved", 
            Arrays.<TypeReference<?>>asList(new TypeReference<Address>(true) {}));
    ;

    @Deprecated
    protected DocumentRegistry(String contractAddress, Web3j web3j, Credentials credentials,
            BigInteger gasPrice, BigInteger gasLimit) {
        super(BINARY, contractAddress, web3j, credentials, gasPrice, gasLimit);
    }

    protected DocumentRegistry(String contractAddress, Web3j web3j, Credentials credentials,
            ContractGasProvider contractGasProvider) {
        super(BINARY, contractAddress, web3j, credentials, contractGasProvider);
    }

    @Deprecated
    protected DocumentRegistry(String contractAddress, Web3j web3j,
            TransactionManager transactionManager, BigInteger gasPrice, BigInteger gasLimit) {
        super(BINARY, contractAddress, web3j, transactionManager, gasPrice, gasLimit);
    }

    protected DocumentRegistry(String contractAddress, Web3j web3j,
            TransactionManager transactionManager, ContractGasProvider contractGasProvider) {
        super(BINARY, contractAddress, web3j, transactionManager, contractGasProvider);
    }

    public static List<CredentialIssuedEventResponse> getCredentialIssuedEvents(
            TransactionReceipt transactionReceipt) {
        List<Contract.EventValuesWithLog> valueList = staticExtractEventParametersWithLog(CREDENTIALISSUED_EVENT, transactionReceipt);
        ArrayList<CredentialIssuedEventResponse> responses = new ArrayList<CredentialIssuedEventResponse>(valueList.size());
        for (Contract.EventValuesWithLog eventValues : valueList) {
            CredentialIssuedEventResponse typedResponse = new CredentialIssuedEventResponse();
            typedResponse.log = eventValues.getLog();
            typedResponse.docHash = (byte[]) eventValues.getIndexedValues().get(0).getValue();
            typedResponse.issuer = (String) eventValues.getIndexedValues().get(1).getValue();
            typedResponse.issuedAt = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();
            responses.add(typedResponse);
        }
        return responses;
    }

    public static CredentialIssuedEventResponse getCredentialIssuedEventFromLog(Log log) {
        Contract.EventValuesWithLog eventValues = staticExtractEventParametersWithLog(CREDENTIALISSUED_EVENT, log);
        CredentialIssuedEventResponse typedResponse = new CredentialIssuedEventResponse();
        typedResponse.log = log;
        typedResponse.docHash = (byte[]) eventValues.getIndexedValues().get(0).getValue();
        typedResponse.issuer = (String) eventValues.getIndexedValues().get(1).getValue();
        typedResponse.issuedAt = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();
        return typedResponse;
    }

    public Flowable<CredentialIssuedEventResponse> credentialIssuedEventFlowable(EthFilter filter) {
        return web3j.ethLogFlowable(filter).map(log -> getCredentialIssuedEventFromLog(log));
    }

    public Flowable<CredentialIssuedEventResponse> credentialIssuedEventFlowable(
            DefaultBlockParameter startBlock, DefaultBlockParameter endBlock) {
        EthFilter filter = new EthFilter(startBlock, endBlock, getContractAddress());
        filter.addSingleTopic(EventEncoder.encode(CREDENTIALISSUED_EVENT));
        return credentialIssuedEventFlowable(filter);
    }

    public static List<CredentialRevokedEventResponse> getCredentialRevokedEvents(
            TransactionReceipt transactionReceipt) {
        List<Contract.EventValuesWithLog> valueList = staticExtractEventParametersWithLog(CREDENTIALREVOKED_EVENT, transactionReceipt);
        ArrayList<CredentialRevokedEventResponse> responses = new ArrayList<CredentialRevokedEventResponse>(valueList.size());
        for (Contract.EventValuesWithLog eventValues : valueList) {
            CredentialRevokedEventResponse typedResponse = new CredentialRevokedEventResponse();
            typedResponse.log = eventValues.getLog();
            typedResponse.docHash = (byte[]) eventValues.getIndexedValues().get(0).getValue();
            typedResponse.issuer = (String) eventValues.getIndexedValues().get(1).getValue();
            typedResponse.revokedAt = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();
            responses.add(typedResponse);
        }
        return responses;
    }

    public static CredentialRevokedEventResponse getCredentialRevokedEventFromLog(Log log) {
        Contract.EventValuesWithLog eventValues = staticExtractEventParametersWithLog(CREDENTIALREVOKED_EVENT, log);
        CredentialRevokedEventResponse typedResponse = new CredentialRevokedEventResponse();
        typedResponse.log = log;
        typedResponse.docHash = (byte[]) eventValues.getIndexedValues().get(0).getValue();
        typedResponse.issuer = (String) eventValues.getIndexedValues().get(1).getValue();
        typedResponse.revokedAt = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();
        return typedResponse;
    }

    public Flowable<CredentialRevokedEventResponse> credentialRevokedEventFlowable(
            EthFilter filter) {
        return web3j.ethLogFlowable(filter).map(log -> getCredentialRevokedEventFromLog(log));
    }

    public Flowable<CredentialRevokedEventResponse> credentialRevokedEventFlowable(
            DefaultBlockParameter startBlock, DefaultBlockParameter endBlock) {
        EthFilter filter = new EthFilter(startBlock, endBlock, getContractAddress());
        filter.addSingleTopic(EventEncoder.encode(CREDENTIALREVOKED_EVENT));
        return credentialRevokedEventFlowable(filter);
    }

    public static List<InstituteAuthorizedEventResponse> getInstituteAuthorizedEvents(
            TransactionReceipt transactionReceipt) {
        List<Contract.EventValuesWithLog> valueList = staticExtractEventParametersWithLog(INSTITUTEAUTHORIZED_EVENT, transactionReceipt);
        ArrayList<InstituteAuthorizedEventResponse> responses = new ArrayList<InstituteAuthorizedEventResponse>(valueList.size());
        for (Contract.EventValuesWithLog eventValues : valueList) {
            InstituteAuthorizedEventResponse typedResponse = new InstituteAuthorizedEventResponse();
            typedResponse.log = eventValues.getLog();
            typedResponse.institute = (String) eventValues.getIndexedValues().get(0).getValue();
            responses.add(typedResponse);
        }
        return responses;
    }

    public static InstituteAuthorizedEventResponse getInstituteAuthorizedEventFromLog(Log log) {
        Contract.EventValuesWithLog eventValues = staticExtractEventParametersWithLog(INSTITUTEAUTHORIZED_EVENT, log);
        InstituteAuthorizedEventResponse typedResponse = new InstituteAuthorizedEventResponse();
        typedResponse.log = log;
        typedResponse.institute = (String) eventValues.getIndexedValues().get(0).getValue();
        return typedResponse;
    }

    public Flowable<InstituteAuthorizedEventResponse> instituteAuthorizedEventFlowable(
            EthFilter filter) {
        return web3j.ethLogFlowable(filter).map(log -> getInstituteAuthorizedEventFromLog(log));
    }

    public Flowable<InstituteAuthorizedEventResponse> instituteAuthorizedEventFlowable(
            DefaultBlockParameter startBlock, DefaultBlockParameter endBlock) {
        EthFilter filter = new EthFilter(startBlock, endBlock, getContractAddress());
        filter.addSingleTopic(EventEncoder.encode(INSTITUTEAUTHORIZED_EVENT));
        return instituteAuthorizedEventFlowable(filter);
    }

    public static List<InstituteRemovedEventResponse> getInstituteRemovedEvents(
            TransactionReceipt transactionReceipt) {
        List<Contract.EventValuesWithLog> valueList = staticExtractEventParametersWithLog(INSTITUTEREMOVED_EVENT, transactionReceipt);
        ArrayList<InstituteRemovedEventResponse> responses = new ArrayList<InstituteRemovedEventResponse>(valueList.size());
        for (Contract.EventValuesWithLog eventValues : valueList) {
            InstituteRemovedEventResponse typedResponse = new InstituteRemovedEventResponse();
            typedResponse.log = eventValues.getLog();
            typedResponse.institute = (String) eventValues.getIndexedValues().get(0).getValue();
            responses.add(typedResponse);
        }
        return responses;
    }

    public static InstituteRemovedEventResponse getInstituteRemovedEventFromLog(Log log) {
        Contract.EventValuesWithLog eventValues = staticExtractEventParametersWithLog(INSTITUTEREMOVED_EVENT, log);
        InstituteRemovedEventResponse typedResponse = new InstituteRemovedEventResponse();
        typedResponse.log = log;
        typedResponse.institute = (String) eventValues.getIndexedValues().get(0).getValue();
        return typedResponse;
    }

    public Flowable<InstituteRemovedEventResponse> instituteRemovedEventFlowable(EthFilter filter) {
        return web3j.ethLogFlowable(filter).map(log -> getInstituteRemovedEventFromLog(log));
    }

    public Flowable<InstituteRemovedEventResponse> instituteRemovedEventFlowable(
            DefaultBlockParameter startBlock, DefaultBlockParameter endBlock) {
        EthFilter filter = new EthFilter(startBlock, endBlock, getContractAddress());
        filter.addSingleTopic(EventEncoder.encode(INSTITUTEREMOVED_EVENT));
        return instituteRemovedEventFlowable(filter);
    }

    public RemoteFunctionCall<TransactionReceipt> authorizeInstitute(String institute) {
        final Function function = new Function(
                FUNC_AUTHORIZEINSTITUTE, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, institute)), 
                Collections.<TypeReference<?>>emptyList());
        return executeRemoteCallTransaction(function);
    }

    public RemoteFunctionCall<Boolean> authorized(String param0) {
        final Function function = new Function(FUNC_AUTHORIZED, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, param0)), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Bool>() {}));
        return executeRemoteCallSingleValueReturn(function, Boolean.class);
    }

    public RemoteFunctionCall<TransactionReceipt> issueCredential(byte[] docHash) {
        final Function function = new Function(
                FUNC_ISSUECREDENTIAL, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.generated.Bytes32(docHash)), 
                Collections.<TypeReference<?>>emptyList());
        return executeRemoteCallTransaction(function);
    }

    public RemoteFunctionCall<String> owner() {
        final Function function = new Function(FUNC_OWNER, 
                Arrays.<Type>asList(), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Address>() {}));
        return executeRemoteCallSingleValueReturn(function, String.class);
    }

    public RemoteFunctionCall<TransactionReceipt> removeInstitute(String institute) {
        final Function function = new Function(
                FUNC_REMOVEINSTITUTE, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.Address(160, institute)), 
                Collections.<TypeReference<?>>emptyList());
        return executeRemoteCallTransaction(function);
    }

    public RemoteFunctionCall<TransactionReceipt> revokeCredential(byte[] docHash) {
        final Function function = new Function(
                FUNC_REVOKECREDENTIAL, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.generated.Bytes32(docHash)), 
                Collections.<TypeReference<?>>emptyList());
        return executeRemoteCallTransaction(function);
    }

    public RemoteFunctionCall<Tuple4<Boolean, Boolean, String, BigInteger>> verifyCredential(
            byte[] docHash) {
        final Function function = new Function(FUNC_VERIFYCREDENTIAL, 
                Arrays.<Type>asList(new org.web3j.abi.datatypes.generated.Bytes32(docHash)), 
                Arrays.<TypeReference<?>>asList(new TypeReference<Bool>() {}, new TypeReference<Bool>() {}, new TypeReference<Address>() {}, new TypeReference<Uint256>() {}));
        return new RemoteFunctionCall<Tuple4<Boolean, Boolean, String, BigInteger>>(function,
                new Callable<Tuple4<Boolean, Boolean, String, BigInteger>>() {
                    @Override
                    public Tuple4<Boolean, Boolean, String, BigInteger> call() throws Exception {
                        List<Type> results = executeCallMultipleValueReturn(function);
                        return new Tuple4<Boolean, Boolean, String, BigInteger>(
                                (Boolean) results.get(0).getValue(), 
                                (Boolean) results.get(1).getValue(), 
                                (String) results.get(2).getValue(), 
                                (BigInteger) results.get(3).getValue());
                    }
                });
    }

    @Deprecated
    public static DocumentRegistry load(String contractAddress, Web3j web3j,
            Credentials credentials, BigInteger gasPrice, BigInteger gasLimit) {
        return new DocumentRegistry(contractAddress, web3j, credentials, gasPrice, gasLimit);
    }

    @Deprecated
    public static DocumentRegistry load(String contractAddress, Web3j web3j,
            TransactionManager transactionManager, BigInteger gasPrice, BigInteger gasLimit) {
        return new DocumentRegistry(contractAddress, web3j, transactionManager, gasPrice, gasLimit);
    }

    public static DocumentRegistry load(String contractAddress, Web3j web3j,
            Credentials credentials, ContractGasProvider contractGasProvider) {
        return new DocumentRegistry(contractAddress, web3j, credentials, contractGasProvider);
    }

    public static DocumentRegistry load(String contractAddress, Web3j web3j,
            TransactionManager transactionManager, ContractGasProvider contractGasProvider) {
        return new DocumentRegistry(contractAddress, web3j, transactionManager, contractGasProvider);
    }

    public static RemoteCall<DocumentRegistry> deploy(Web3j web3j, Credentials credentials,
            ContractGasProvider contractGasProvider) {
        return deployRemoteCall(DocumentRegistry.class, web3j, credentials, contractGasProvider, getDeploymentBinary(), "");
    }

    public static RemoteCall<DocumentRegistry> deploy(Web3j web3j,
            TransactionManager transactionManager, ContractGasProvider contractGasProvider) {
        return deployRemoteCall(DocumentRegistry.class, web3j, transactionManager, contractGasProvider, getDeploymentBinary(), "");
    }

    @Deprecated
    public static RemoteCall<DocumentRegistry> deploy(Web3j web3j, Credentials credentials,
            BigInteger gasPrice, BigInteger gasLimit) {
        return deployRemoteCall(DocumentRegistry.class, web3j, credentials, gasPrice, gasLimit, getDeploymentBinary(), "");
    }

    @Deprecated
    public static RemoteCall<DocumentRegistry> deploy(Web3j web3j,
            TransactionManager transactionManager, BigInteger gasPrice, BigInteger gasLimit) {
        return deployRemoteCall(DocumentRegistry.class, web3j, transactionManager, gasPrice, gasLimit, getDeploymentBinary(), "");
    }

    public static void linkLibraries(List<Contract.LinkReference> references) {
        librariesLinkedBinary = linkBinaryWithReferences(BINARY, references);
    }

    private static String getDeploymentBinary() {
        if (librariesLinkedBinary != null) {
            return librariesLinkedBinary;
        } else {
            return BINARY;
        }
    }

    public static class CredentialIssuedEventResponse extends BaseEventResponse {
        public byte[] docHash;

        public String issuer;

        public BigInteger issuedAt;
    }

    public static class CredentialRevokedEventResponse extends BaseEventResponse {
        public byte[] docHash;

        public String issuer;

        public BigInteger revokedAt;
    }

    public static class InstituteAuthorizedEventResponse extends BaseEventResponse {
        public String institute;
    }

    public static class InstituteRemovedEventResponse extends BaseEventResponse {
        public String institute;
    }
}
