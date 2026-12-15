import React from 'react';
import ReactDOM from 'react-dom/client';
import './styles/common.css';
import App from './App';
import ApiService from './service/ApiService';

ApiService.installSessionGuard();

const root = ReactDOM.createRoot(document.getElementById('root'));
root.render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
